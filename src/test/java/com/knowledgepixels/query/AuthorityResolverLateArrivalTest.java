package com.knowledgepixels.query;

import com.knowledgepixels.query.vocabulary.GEN;
import com.knowledgepixels.query.vocabulary.NPAT;
import com.knowledgepixels.query.vocabulary.SpacesVocab;
import org.eclipse.rdf4j.query.QueryLanguage;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nanopub.vocabulary.NPA;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A record can be loaded in an earlier cycle than the record that gives it effect. The
 * incremental cycle then has to reach the same state as a build from scratch over the
 * same records. Each test loads the records in the unfavourable order, one per cycle.
 */
class AuthorityResolverLateArrivalTest {

    private static final String HASH = "latearrival";
    private static final String SPACES = "spaces", TRUST = "trust";
    private static final String EX = "http://example.org/";
    private static final String SPACE = EX + "space", REF = NPA.NAMESPACE + "space/RAroot_x";
    private static final String PREFIXES = "PREFIX npa: <" + NPA.NAMESPACE + "> PREFIX gen: <" + GEN.NAMESPACE + "> ";

    private InMemoryTripleStore store;
    private long loadCounter;

    @BeforeEach
    void resetSingletons() throws Exception {
        for (Class<?> cls : new Class<?>[]{AuthorityResolver.class, TrustStateRegistry.class}) {
            Field f = cls.getDeclaredField("instance");
            f.setAccessible(true);
            f.set(null, null);
        }
        loadCounter = 0;
    }

    // ---------------- records ----------------

    private void account(String agent) {
        store.update(TRUST, PREFIXES + """
                INSERT DATA { GRAPH <%s> { <%sacct-%s> a npa:AccountState ;
                    npa:agent <%s%s> ; npa:pubkey "key-%s" ; npa:trustStatus npa:loaded . } }"""
                .formatted(NPAT.forHash(HASH), EX, agent, EX, agent, agent));
    }

    /** Loads one nanopub: its extraction rows and its load number. */
    private void load(String np, String rows) {
        loadCounter++;
        store.update(SPACES, PREFIXES + "INSERT DATA { GRAPH <" + SpacesVocab.SPACES_GRAPH + "> { " + rows + " } "
                + "GRAPH <" + NPA.GRAPH + "> { <" + EX + np + "> npa:hasLoadNumber " + loadCounter + " } }");
        store.update(SPACES, PREFIXES + "DELETE WHERE { GRAPH <" + NPA.GRAPH + "> { npa:thisRepo npa:currentLoadCounter ?c } }");
        store.update(SPACES, PREFIXES + "INSERT DATA { GRAPH <" + NPA.GRAPH + "> { npa:thisRepo npa:currentLoadCounter "
                + loadCounter + " } }");
    }

    private void definition(String rootAdmin) {
        load("np-def", """
                <%1$s> a npa:SpaceRef ; npa:spaceIri <%2$s> ; npa:rootNanopub <%3$snp-def> .
                <%3$sdef> a npa:SpaceDefinition ; npa:forSpaceRef <%1$s> ; npa:hasRootAdmin <%3$s%4$s> ;
                    npa:pubkeyHash "key-%4$s" ; npa:viaNanopub <%3$snp-def> ."""
                .formatted(REF, SPACE, EX, rootAdmin));
    }

    private void grant(String name, String signer, String agent, String property, String predicate) {
        load("np-" + name, """
                <%1$sri-%2$s> a gen:RoleInstantiation ; npa:forSpace <%3$s> ; npa:forAgent <%1$s%4$s> ;
                    npa:%5$s <%6$s> ; npa:pubkeyHash "key-%7$s" ; npa:viaNanopub <%1$snp-%2$s> ."""
                .formatted(EX, name, SPACE, agent, property, predicate, signer));
    }

    private void adminGrant(String name, String signer, String agent) {
        grant(name, signer, agent, "inverseProperty", GEN.HAS_ADMIN.stringValue());
    }

    /** Declares a role of the given tier and attaches it to the space, signed by {@code signer}. */
    private void role(String name, String tier, String signer) {
        load("np-decl-" + name, """
                <%1$sdecl-%2$s> a npa:RoleDeclaration ; npa:role <%1$snp-decl-%2$s/role> ; npa:hasRoleType gen:%3$s ;
                    gen:hasInverseProperty <%1$shas-%2$s> ; npa:viaNanopub <%1$snp-decl-%2$s> ."""
                .formatted(EX, name, tier));
        load("np-attach-" + name, """
                <%1$sattach-%2$s> a gen:RoleAssignment ; npa:forSpace <%3$s> ; gen:hasRole <%1$snp-decl-%2$s/role> ;
                    npa:pubkeyHash "key-%4$s" ; npa:viaNanopub <%1$snp-attach-%2$s> ."""
                .formatted(EX, name, SPACE, signer));
    }

    // ---------------- cycles and checks ----------------

    private void fullBuild() {
        AuthorityResolver.get().runFullBuild(HASH);
    }

    private void cycle() {
        AuthorityResolver resolver = AuthorityResolver.get();
        resolver.runIncrementalCycle(resolver.getCurrentSpaceStateGraph());
    }

    private boolean holds(String agent, String tier) {
        String ask = PREFIXES + "ASK { GRAPH <" + AuthorityResolver.get().getCurrentSpaceStateGraph() + "> { "
                + "?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + REF + "> ; npa:forAgent <" + EX + agent + "> ; "
                + "npa:hasRoleType gen:" + tier + " } }";
        try (RepositoryConnection c = store.connection(SPACES)) {
            return c.prepareBooleanQuery(QueryLanguage.SPARQL, ask).evaluate();
        }
    }

    // ---------------- tests ----------------

    @Test
    void adminGrantLoadedBeforeTheDefinition_countsOnceTheDefinitionArrives() {
        try (InMemoryTripleStore s = new InMemoryTripleStore()) {
            store = s;
            account("root");
            adminGrant("g1", "root", "root");
            adminGrant("g2", "root", "bob");
            fullBuild();
            assertFalse(holds("bob", "AdminRole"), "precondition: no definition, so no admins yet");

            definition("root");
            cycle();

            assertTrue(holds("root", "AdminRole"), "the root admin's own grant counts once the definition is there");
            assertTrue(holds("bob", "AdminRole"), "and so does the grant the root admin signed before");
            assertFalse(AuthorityResolver.get().readNeedsFullRebuild(), "nothing was taken away, so no rebuild is due");
        }
    }

    @Test
    void adminGrantLoadedBeforeItsSignerBecameAdmin_countsOnceTheSignerIsAdmin() {
        try (InMemoryTripleStore s = new InMemoryTripleStore()) {
            store = s;
            account("root");
            account("alice");
            definition("root");
            adminGrant("g1", "root", "root");
            fullBuild();

            adminGrant("g3", "alice", "bob");
            cycle();
            assertFalse(holds("bob", "AdminRole"), "alice is not an admin yet, so her grant has no effect");

            adminGrant("g2", "root", "alice");
            cycle();

            assertTrue(holds("alice", "AdminRole"));
            assertTrue(holds("bob", "AdminRole"), "alice's earlier grant counts now that she is an admin");
        }
    }

    @Test
    void outsidersAdminGrantLoadedBeforeTheDefinition_stillHasNoEffect() {
        try (InMemoryTripleStore s = new InMemoryTripleStore()) {
            store = s;
            account("root");
            account("mallory");
            adminGrant("g1", "root", "root");
            adminGrant("gm", "mallory", "mallory");
            fullBuild();

            definition("root");
            cycle();

            assertTrue(holds("root", "AdminRole"));
            assertFalse(holds("mallory", "AdminRole"), "the late pass admits only what a full build admits");
        }
    }

    @Test
    void memberGrantLoadedBeforeItsSignerBecameMaintainer_countsOnceTheSignerIsMaintainer() {
        try (InMemoryTripleStore s = new InMemoryTripleStore()) {
            store = s;
            account("root");
            account("mona");
            definition("root");
            adminGrant("g1", "root", "root");
            role("maintainer", "MaintainerRole", "root");
            role("member", "MemberRole", "root");
            fullBuild();

            grant("m1", "mona", "mallory", "inverseProperty", EX + "has-member");
            cycle();
            assertFalse(holds("mallory", "MemberRole"), "mona is not a maintainer yet");

            grant("m2", "root", "mona", "inverseProperty", EX + "has-maintainer");
            cycle();

            assertTrue(holds("mona", "MaintainerRole"));
            assertTrue(holds("mallory", "MemberRole"), "mona's earlier grant counts now that she is a maintainer");
        }
    }

    @Test
    void observerGrantLoadedBeforeItsSignerBecameMember_countsOnceTheSignerIsMember() {
        try (InMemoryTripleStore s = new InMemoryTripleStore()) {
            store = s;
            account("root");
            account("mia");
            definition("root");
            adminGrant("g1", "root", "root");
            role("member", "MemberRole", "root");
            role("observer", "ObserverRole", "root");
            fullBuild();

            grant("o1", "mia", "olaf", "inverseProperty", EX + "has-observer");
            cycle();
            assertFalse(holds("olaf", "ObserverRole"), "mia is not a member yet");

            grant("m1", "root", "mia", "inverseProperty", EX + "has-member");
            cycle();

            assertTrue(holds("mia", "MemberRole"));
            assertTrue(holds("olaf", "ObserverRole"), "mia's earlier grant counts now that she is a member");
        }
    }

}
