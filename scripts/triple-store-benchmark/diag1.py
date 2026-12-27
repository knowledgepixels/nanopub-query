X = '<https://w3id.org/np/RAylrvDsnL1RisAvEmKcC8bdbsvKdKMbqpIJgWkre0TNE>'
ADM = """graph npa:graph { ?np npa:hasValidSignatureForPublicKey ?pk . ?np dct:created ?date . ?np ?gp ?g . values ?gp { np:hasAssertion np:hasProvenance np:hasPublicationInfo } }"""
NEX = """graph npa:graph { ?np npa:hasValidSignatureForPublicKey ?pk . filter not exists { ?npx npx:invalidates ?np ; npa:hasValidSignatureForPublicKey ?pk . } ?np dct:created ?date . ?np ?gp ?g . values ?gp { np:hasAssertion np:hasProvenance np:hasPublicationInfo } }"""
OPT = """optional { graph npa:graph { ?np np:hasPublicationInfo ?pig . } graph ?pig { ?np dct:creator ?by . } }"""
U3 = "{ %s ?p ?o } union { ?s %s ?o } union { ?s ?p %s }" % (X, X, X)
UB = "{ { bind(%s as ?s) } union { bind(%s as ?p) } union { bind(%s as ?o) } } ?s ?p ?o ." % (X, X, X)
run([
 ("1  lookup by subject, any graph",            "select * { graph ?g { %s ?p ?o } } limit 100" % X),
 ("2  lookup by object, any graph",             "select * { graph ?g { ?s ?p %s } } limit 100" % X),
 ("3  lookup by predicate, any graph",          "select * { graph ?g { ?s %s ?o } } limit 100" % X),
 ("4  the three lookups as a plain union",      "select * { graph ?g { %s } } limit 100" % U3),
 ("5  one bind, then the pattern",              "select * { graph ?g { bind(%s as ?s) ?s ?p ?o } } limit 100" % X),
 ("6  values, then the pattern",                "select * { graph ?g { values ?s { %s } ?s ?p ?o } } limit 100" % X),
 ("7  union of three binds, then pattern (as published)", "select * { graph ?g { %s } } limit 100" % UB),
 ("8  admin graph: nanopub of a given graph",   "select * { graph npa:graph { ?np ?gp <https://w3id.org/np/RAylrvDsnL1RisAvEmKcC8bdbsvKdKMbqpIJgWkre0TNE/pubinfo> } } limit 100"),
 ("9  plain union (4) + admin join",            "select * { graph ?g { %s } %s } limit 100" % (U3, ADM)),
 ("10 (9) + filter not exists",                 "select * { graph ?g { %s } %s } limit 100" % (U3, NEX)),
 ("11 (10) + optional creator = whole query, rewritten", "select * { graph ?g { %s } %s %s } limit 100" % (U3, NEX, OPT)),
 ("12 whole query as published",                "select * { graph ?g { %s } %s %s } limit 100" % (UB, NEX, OPT)),
])
