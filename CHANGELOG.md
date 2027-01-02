## [1.34.8](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.7...nanopub-query-1.34.8) (2027-01-02)

### Bug Fixes

* **core-deps:** update dependency org.nanopub:nanopub to v1.111.1 ([37642e9](https://github.com/knowledgepixels/nanopub-query/commit/37642e93dd4e071e8c78ffe9801a1228859c57a7))

### General maintenance

* setting next snapshot version [skip ci] ([83ae9a2](https://github.com/knowledgepixels/nanopub-query/commit/83ae9a2faf8cb1c859bd1d05d7a6c85434f2b86a))

## [1.34.7](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.6...nanopub-query-1.34.7) (2027-01-01)

### Bug Fixes

* **core-deps:** update dependency org.nanopub:nanopub to v1.111.0 ([0bebc7b](https://github.com/knowledgepixels/nanopub-query/commit/0bebc7bde392b04f009d9a0b221e702e6d5fa690))

### General maintenance

* setting next snapshot version [skip ci] ([8418903](https://github.com/knowledgepixels/nanopub-query/commit/8418903eae24021898747ba74ef226c451a41858))

## [1.34.6](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.5...nanopub-query-1.34.6) (2027-01-01)

### Bug Fixes

* answer a SERVICE clause for another endpoint with 400 ([eb17508](https://github.com/knowledgepixels/nanopub-query/commit/eb175089d5c61e9a216210037bfee6bf876bb068))

### Tests

* make MetricsCollectorTest independent of the class order ([5289c85](https://github.com/knowledgepixels/nanopub-query/commit/5289c85173d2dcaabb19387d03fa32b0ba367ee0))

### General maintenance

* setting next snapshot version [skip ci] ([51caba7](https://github.com/knowledgepixels/nanopub-query/commit/51caba7aa9382d6a59e720371c4e1965a9566d8f))

## [1.34.5](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.4...nanopub-query-1.34.5) (2026-12-30)

### Bug Fixes

* **spaces:** publish the empty state of a trust state without approved accounts ([7b6c3bd](https://github.com/knowledgepixels/nanopub-query/commit/7b6c3bdc2d140c1fbfc50fed782edc5ccb5a8a5f))

### General maintenance

* setting next snapshot version [skip ci] ([afeddb5](https://github.com/knowledgepixels/nanopub-query/commit/afeddb59048cdac9b33f608236358588d7654acc))

## [1.34.4](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.3...nanopub-query-1.34.4) (2026-12-30)

### Bug Fixes

* **api:** bring inline queries and SERVICE clauses under the query limits ([9e36102](https://github.com/knowledgepixels/nanopub-query/commit/9e3610298418dc8e0517ea71cc67eacbe4ea3957))
* **cors:** let pages from other origins read the status headers ([96b727b](https://github.com/knowledgepixels/nanopub-query/commit/96b727b52a8e485db431e21e0dc2256a51eddf81))
* **repo:** limit the queries sent to a repository directly ([77fdb22](https://github.com/knowledgepixels/nanopub-query/commit/77fdb227f42dfab69277db50c68358c40daa19b8))

### General maintenance

* setting next snapshot version [skip ci] ([a72cbdf](https://github.com/knowledgepixels/nanopub-query/commit/a72cbdfe672857f68c0f2155c31c532d9161b82e))

## [1.34.3](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.2...nanopub-query-1.34.3) (2026-12-30)

### Bug Fixes

* **compose:** put RDF4J on a network of its own ([c6989c5](https://github.com/knowledgepixels/nanopub-query/commit/c6989c562b0d824a0415355621dab56ade93ae9c))
* **repo:** run SERVICE clauses that name this instance on it ([8457f4b](https://github.com/knowledgepixels/nanopub-query/commit/8457f4b4c923327f19c3421be131c56e7b202dd7))

### Tests

* **api:** send requests through the /api proxy ([316b416](https://github.com/knowledgepixels/nanopub-query/commit/316b4161fa1a05b41bf4c5447c61ec6bd81decfb))

### General maintenance

* setting next snapshot version [skip ci] ([ec74dab](https://github.com/knowledgepixels/nanopub-query/commit/ec74dabd3f9a856ab7453444bb72625e21e8e14f))

### Refactoring

* **api:** move the /api proxy interceptor into a class of its own ([cfd5071](https://github.com/knowledgepixels/nanopub-query/commit/cfd5071bb65d9beda034994df42f899da228d83a))

## [1.34.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.1...nanopub-query-1.34.2) (2026-12-28)

### Bug Fixes

* **api:** forward recognised API calls to RDF4J again ([9d40c65](https://github.com/knowledgepixels/nanopub-query/commit/9d40c658ee6f8b7892be0d2975aa82b55a34d4e9))

### General maintenance

* setting next snapshot version [skip ci] ([7de6b9c](https://github.com/knowledgepixels/nanopub-query/commit/7de6b9c0973de179dfae6d55ff0154243afd91cc))

## [1.34.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.34.0...nanopub-query-1.34.1) (2026-12-28)

### Bug Fixes

* **api:** pass on only recognised API calls and check IRI values ([2e44389](https://github.com/knowledgepixels/nanopub-query/commit/2e4438904a08e47d30dcf064176c3da6dab2eb39))
* **nginx:** let only SPARQL queries through /repo ([b1b6585](https://github.com/knowledgepixels/nanopub-query/commit/b1b65854f69e1f735d90cb5b4764901a253ca4be))
* **pages:** escape the labels in the pubkeys and types lists ([9548f27](https://github.com/knowledgepixels/nanopub-query/commit/9548f27078159e1ec058e6f42f79a6e5debc1028))

### General maintenance

* **scripts:** add triple store benchmark scripts ([#304](https://github.com/knowledgepixels/nanopub-query/issues/304)) ([cc8beb7](https://github.com/knowledgepixels/nanopub-query/commit/cc8beb74bd6034dad6b0691c1cb6d164e46c5fdd))
* setting next snapshot version [skip ci] ([cf784c4](https://github.com/knowledgepixels/nanopub-query/commit/cf784c4ad1e8c9fe37b4d85c0d4235a9fb8226dc))

## [1.34.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.33.1...nanopub-query-1.34.0) (2026-12-23)

### Features

* **api:** cap evaluations per query and per repository ([b101ec4](https://github.com/knowledgepixels/nanopub-query/commit/b101ec4e752ff07ddb1e4e74f8f49d9ccfb07973))

### Dependency updates

* **core-deps:** update dependency io.micrometer:micrometer-registry-prometheus to v1.17.4 ([a6e96f7](https://github.com/knowledgepixels/nanopub-query/commit/a6e96f78f44f2d3b67e9f738168c4f011249bcbb))
* **core-deps:** update dependency org.eclipse.rdf4j:rdf4j-bom to v5.3.3 ([54075e2](https://github.com/knowledgepixels/nanopub-query/commit/54075e2c0860060ae9c5a83a949d2d876ca35551))
* **core-deps:** update dependency org.nanopub:nanopub to v1.104.0 ([415fd1d](https://github.com/knowledgepixels/nanopub-query/commit/415fd1da4751e42e5905afe6e429f3d6ef2e8789))
* **deps:** update vertx.version to v5.2.5 ([ac1fd36](https://github.com/knowledgepixels/nanopub-query/commit/ac1fd36a1c5802290b5a5d5b340b8620e73e4c25))

### Bug Fixes

* **spaces:** take root admins only from the root definition of a space ref ([bc012cd](https://github.com/knowledgepixels/nanopub-query/commit/bc012cd1718649ee0d3198552d18f69bccc62e7e))

### Tests

* make a TypeRepos test independent of the order of the test classes ([565ae24](https://github.com/knowledgepixels/nanopub-query/commit/565ae2402bea55ef2ce3537de5d81141be3ca277))

### Build and continuous integration

* **deps:** update dependency com.google.cloud.tools:jib-maven-plugin to v3.5.4 ([7c28663](https://github.com/knowledgepixels/nanopub-query/commit/7c28663f3bd9e0c7774e855c9082cf62a5496d9f))
* **deps:** update dependency node to v24.24.0 ([fc2716a](https://github.com/knowledgepixels/nanopub-query/commit/fc2716abdf88ead67013b8a53f23ce0ba8b4969c))
* **deps:** update dependency node to v26 ([3a46c7e](https://github.com/knowledgepixels/nanopub-query/commit/3a46c7e19ea1598e246bae7af064908d5f7f9bbb))

### General maintenance

* setting next snapshot version [skip ci] ([c45a2a3](https://github.com/knowledgepixels/nanopub-query/commit/c45a2a3989777affca107b3784c93946b7d9b3d2))

## [1.33.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.33.0...nanopub-query-1.33.1) (2026-12-17)

### Bug Fixes

* **spaces:** close three ways for an agent without a role to affect a space ([243a3ae](https://github.com/knowledgepixels/nanopub-query/commit/243a3aeb3ba2045da31e0283766b4c24656e2239)), closes [#296](https://github.com/knowledgepixels/nanopub-query/issues/296) [#296](https://github.com/knowledgepixels/nanopub-query/issues/296)

### General maintenance

* setting next snapshot version [skip ci] ([468c122](https://github.com/knowledgepixels/nanopub-query/commit/468c1222522e13af7a6c1e498308c1df541872fc))

## [1.33.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.32.0...nanopub-query-1.33.0) (2026-12-16)

### Features

* **spaces:** a root definition counts only under an approved key ([0a54697](https://github.com/knowledgepixels/nanopub-query/commit/0a546975d62c0617e3dad78b815b549834f489b8))

### General maintenance

* setting next snapshot version [skip ci] ([7256a57](https://github.com/knowledgepixels/nanopub-query/commit/7256a57e6d14e2ec7e15727f0ef7a9a7a5318bf5))

## [1.32.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.31.2...nanopub-query-1.32.0) (2026-12-16)

### Features

* **spaces:** treat the signer of a root definition as a root admin ([d8dae1e](https://github.com/knowledgepixels/nanopub-query/commit/d8dae1e2fb593092d2f86582105c346d0400ca09))

### Dependency updates

* **core-deps:** update dependency org.nanopub:nanopub to v1.103.0 ([be73405](https://github.com/knowledgepixels/nanopub-query/commit/be734057b86f2bb1752fb872661c51ad90a2d15e))
* **deps:** update vertx.version to v5.2.4 ([e16ed73](https://github.com/knowledgepixels/nanopub-query/commit/e16ed73933618cd21eebaea82532bb092ac4b726))

### General maintenance

* setting next snapshot version [skip ci] ([467efa7](https://github.com/knowledgepixels/nanopub-query/commit/467efa7bee29aefc270a71b6388018d9ff6e3836))

## [1.31.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.31.1...nanopub-query-1.31.2) (2026-12-15)

### Bug Fixes

* **spaces:** admit role grants loaded before what gives them effect ([a2c9e96](https://github.com/knowledgepixels/nanopub-query/commit/a2c9e9662b79e5fce248f8f1f4997c5fdc7bc5b4))

### Documentation

* **spaces:** correct the regular/inverse role directions in comments ([b7bb577](https://github.com/knowledgepixels/nanopub-query/commit/b7bb577c0dae0343d1030e1d828c28706275983a)), closes [#62](https://github.com/knowledgepixels/nanopub-query/issues/62)

### Tests

* **spaces:** replay live space records through the resolver ([786443d](https://github.com/knowledgepixels/nanopub-query/commit/786443d89ef647c1c1344931f811083a2c5a077d))

### General maintenance

* setting next snapshot version [skip ci] ([0343ee9](https://github.com/knowledgepixels/nanopub-query/commit/0343ee9358dae3548f01f85a9bf93b0a2e6c6d24))

## [1.31.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.31.0...nanopub-query-1.31.1) (2026-12-14)

### Bug Fixes

* **spaces:** key the role-grant dedup on the role ([39268ad](https://github.com/knowledgepixels/nanopub-query/commit/39268adc91232b8c95263861663d2b89ee501640))
* **spaces:** validate grants signed by maintainers and members ([9a9e5d7](https://github.com/knowledgepixels/nanopub-query/commit/9a9e5d77e3ae72383afc2b50a08a26c8af382e11))

### General maintenance

* setting next snapshot version [skip ci] ([89c4a27](https://github.com/knowledgepixels/nanopub-query/commit/89c4a27ead2b793fe6fb569c5e4fc950a16475bd))

## [1.31.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.30.3...nanopub-query-1.31.0) (2026-12-14)

### Features

* **loader:** create new type repos at a bounded rate ([32b0ff3](https://github.com/knowledgepixels/nanopub-query/commit/32b0ff39b2e3503c8f7f0f6693b7362901db1bec))

### Bug Fixes

* **compose:** run rdf4j's explicit GCs concurrently, no heap dump on OOM ([3716d91](https://github.com/knowledgepixels/nanopub-query/commit/3716d91259c6f8d19a3fba77039af0f241c7b39e))
* **rdf4j:** keep 30 days of server logs ([54093f6](https://github.com/knowledgepixels/nanopub-query/commit/54093f611cc59411118e1c4998dff2c25b8556c6))
* **spaces:** let only root admins or the admin itself revoke an admin role ([8fd1273](https://github.com/knowledgepixels/nanopub-query/commit/8fd12734590a997f26eb83d1adcbc4b08664ba53))
* **spaces:** require an admin revocation to name the space's own IRI ([0a2ae83](https://github.com/knowledgepixels/nanopub-query/commit/0a2ae83bff70c032f3beacce3d70d7e663173d3d))

### General maintenance

* setting next snapshot version [skip ci] ([01090f8](https://github.com/knowledgepixels/nanopub-query/commit/01090f8485df425cee83d75a5c8ca67601202bb5))

## [1.30.3](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.30.2...nanopub-query-1.30.3) (2026-12-12)

### Bug Fixes

* **loader:** complete interrupted shard-repo creation instead of stalling ([86adfaf](https://github.com/knowledgepixels/nanopub-query/commit/86adfaf982653f675b05d7703e5e9b91fb776d2c)), closes [#206](https://github.com/knowledgepixels/nanopub-query/issues/206)
* **reconciler:** detect and repair nanopubs missing from the full repo ([66edec1](https://github.com/knowledgepixels/nanopub-query/commit/66edec10f7bebde3e2675af0672cb6be261a3636)), closes [#192](https://github.com/knowledgepixels/nanopub-query/issues/192)

### General maintenance

* setting next snapshot version [skip ci] ([7568ea1](https://github.com/knowledgepixels/nanopub-query/commit/7568ea159f819fd5b0ef1063cd675f6596c3c34f))

## [1.30.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.30.1...nanopub-query-1.30.2) (2026-12-08)

### Dependency updates

* **core-deps:** update dependency io.micrometer:micrometer-registry-prometheus to v1.17.3 ([c991005](https://github.com/knowledgepixels/nanopub-query/commit/c9910058216019110eb1a3027822d33282b13b89))
* **core-deps:** update dependency org.nanopub:nanopub to v1.102.1 ([b0da02e](https://github.com/knowledgepixels/nanopub-query/commit/b0da02edc5b4aba00167385250c0cd43ed753cad))
* **core-deps:** update dependency org.nanopub:nanopub to v1.97.1 ([be019d8](https://github.com/knowledgepixels/nanopub-query/commit/be019d8a03c6813b2dfef6887ea8a2e1b7475874))
* **deps:** update dependency maven to v3.10.1 ([80f3311](https://github.com/knowledgepixels/nanopub-query/commit/80f33115bbc0ceced192946e30413dab30590554))
* **deps:** update dependency maven to v3.10.2 ([27be55e](https://github.com/knowledgepixels/nanopub-query/commit/27be55e4ec11c99361e95fcb1edecb36dc646961))
* **deps:** update vertx.version to v5.2.3 ([d5f9827](https://github.com/knowledgepixels/nanopub-query/commit/d5f9827e5ffcba90891547ec9709b5af927af7c7))

### Bug Fixes

* evaluate the preset-deactivation check from this cycle's new assignments ([d5a5cc1](https://github.com/knowledgepixels/nanopub-query/commit/d5a5cc144481dfe4be89ab47df11c5fc77134e8c)), closes [#248](https://github.com/knowledgepixels/nanopub-query/issues/248)
* treat accounts with status capped as approved ([#264](https://github.com/knowledgepixels/nanopub-query/issues/264)) ([1209d61](https://github.com/knowledgepixels/nanopub-query/commit/1209d6144210ec4c9c9eaced81f489b3eb2969d3)), closes [nanopub-registry#119](https://github.com/knowledgepixels/nanopub-registry/issues/119)

### Tests

* **deps:** update dependency org.mockito:mockito-core to v5.25.0 ([28b0d1b](https://github.com/knowledgepixels/nanopub-query/commit/28b0d1b4c81b5ac2828b0951c257d9bfb584b537))

### Build and continuous integration

* **deps:** update actions/setup-java action to v6.2.0 ([7227ba6](https://github.com/knowledgepixels/nanopub-query/commit/7227ba6126d183d9fdb3281c9112e777b51ca731))
* **deps:** update actions/setup-java action to v6.3.0 ([05404d1](https://github.com/knowledgepixels/nanopub-query/commit/05404d1d7507542b84c832db759053d2b4703378))
* **deps:** update actions/setup-node action to v7.2.0 ([25e3541](https://github.com/knowledgepixels/nanopub-query/commit/25e35419a6882c0e203a388941ff509b157347e3))
* **deps:** update dependency com.google.cloud.tools:jib-maven-plugin to v3.5.3 ([aed3407](https://github.com/knowledgepixels/nanopub-query/commit/aed3407b2057de688f228bbf2b5e0abdca3561d0))
* **deps:** update dependency node to v24.22.3 ([5432032](https://github.com/knowledgepixels/nanopub-query/commit/5432032ea7fc6c49f73e8a5a062dbb57c12969af))
* **deps:** update dependency node to v24.23.0 ([0243ce9](https://github.com/knowledgepixels/nanopub-query/commit/0243ce9a9c475e4169b32937128d7d8e4fec48b3))
* **deps:** update dependency org.codehaus.mojo:exec-maven-plugin to v3.7.0 ([a175f8a](https://github.com/knowledgepixels/nanopub-query/commit/a175f8ad05da68f1c62b8b3bb26c70c28fc451fc))
* **deps:** update dependency semantic-release to v25.0.9 ([93e5049](https://github.com/knowledgepixels/nanopub-query/commit/93e5049b6316f8daf45f46ebac13b237bbe8b028))
* **deps:** update dependency semantic-release-preconfigured-conventional-commits to v1.1.159 ([ceb14dd](https://github.com/knowledgepixels/nanopub-query/commit/ceb14dde0c5ed20569ce5c7e32af966eb8289d01))
* **renovate:** rebase PRs only on conflict ([4d02b59](https://github.com/knowledgepixels/nanopub-query/commit/4d02b593d8e64b828e88812b5eb8bd0a1efe526c))

### General maintenance

* setting next snapshot version [skip ci] ([eb504b3](https://github.com/knowledgepixels/nanopub-query/commit/eb504b34177537f8babaed894431b64146db9173))

## [1.30.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.30.0...nanopub-query-1.30.1) (2026-11-05)

### Bug Fixes

* stop retries of an identical /api request from piling up in RDF4J ([eedb72b](https://github.com/knowledgepixels/nanopub-query/commit/eedb72be34ef23a54dd6b5ec3309e5e5112d971e))

### General maintenance

* setting next snapshot version [skip ci] ([5513e3b](https://github.com/knowledgepixels/nanopub-query/commit/5513e3b59ee29f73d5a2dbe7c3a9484cf4bcd097))

## [1.30.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.29.1...nanopub-query-1.30.0) (2026-11-03)

### Features

* **query-stats:** append params to Query stats log line ([3c9721e](https://github.com/knowledgepixels/nanopub-query/commit/3c9721eb84e95b8d96a713d506de65c581ef8250))

### General maintenance

* setting next snapshot version [skip ci] ([920fad7](https://github.com/knowledgepixels/nanopub-query/commit/920fad7f0e1d54d6bfb6014f8710a79e8d145727))

## [1.29.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.29.0...nanopub-query-1.29.1) (2026-11-02)

### Dependency updates

* **core-deps:** update dependency org.nanopub:nanopub to v1.95.1 ([f74f7b0](https://github.com/knowledgepixels/nanopub-query/commit/f74f7b0aa82ad477d620882519147d5b495fc26d))

### Bug Fixes

* **query-stats:** log original API path instead of rewritten rdf4j path ([7295b51](https://github.com/knowledgepixels/nanopub-query/commit/7295b514433710df5bd858313d3125726b0db96c))

### General maintenance

* setting next snapshot version [skip ci] ([abd0f2e](https://github.com/knowledgepixels/nanopub-query/commit/abd0f2e1351a11a32a5dec7c40c50c3117ca3e3e))

## [1.29.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.28.4...nanopub-query-1.29.0) (2026-10-26)

### Features

* allow a query instance to declare itself a test instance ([e593deb](https://github.com/knowledgepixels/nanopub-query/commit/e593deb51b5776d124683af41acb82275010fa12)), closes [#200](https://github.com/knowledgepixels/nanopub-query/issues/200)
* **tools:** add SIB SPARQL editor page alongside YASGUI ([5c6cf7c](https://github.com/knowledgepixels/nanopub-query/commit/5c6cf7c0e34f5842ff9eebeb280625efc9547997)), closes [#51](https://github.com/knowledgepixels/nanopub-query/issues/51)

### Dependency updates

* **core-deps:** update dependency org.nanopub:nanopub to v1.95.0 ([1ef29a7](https://github.com/knowledgepixels/nanopub-query/commit/1ef29a740ba7931ecd3ddd6a689b77cad1736977))

### Build and continuous integration

* **deps:** update dependency org.apache.maven.plugins:maven-surefire-plugin to v3.6.1 ([17edb5d](https://github.com/knowledgepixels/nanopub-query/commit/17edb5d81ce8487c5294d4bbd0980935eaac96a6))
* **deps:** update dependency org.jacoco:jacoco-maven-plugin to v0.8.16 ([8b2cf01](https://github.com/knowledgepixels/nanopub-query/commit/8b2cf0103d7bdc5400be0f1f3a766c66d62325cb))

### General maintenance

* setting next snapshot version [skip ci] ([e1b7af4](https://github.com/knowledgepixels/nanopub-query/commit/e1b7af44cb4b30e74f132b311dba7e419d39b207))

## [1.28.4](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.28.3...nanopub-query-1.28.4) (2026-10-23)

### Bug Fixes

* complete the start promise once the servers listen ([d0e160b](https://github.com/knowledgepixels/nanopub-query/commit/d0e160b507b42cb1b038f9a91b5c39bea3e889fc))

### General maintenance

* setting next snapshot version [skip ci] ([865abb6](https://github.com/knowledgepixels/nanopub-query/commit/865abb681a214d16f0a824e0808f328f09205f7e))

## [1.28.3](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.28.2...nanopub-query-1.28.3) (2026-10-23)

### Dependency updates

* **core-deps:** update dependency io.micrometer:micrometer-registry-prometheus to v1.17.2 ([d283a5a](https://github.com/knowledgepixels/nanopub-query/commit/d283a5a84d7bf2918c44f7e44de373608a6020e0))
* **core-deps:** update Vert.x to 5.2.1 and Micrometer to 1.17.1 ([6a812e8](https://github.com/knowledgepixels/nanopub-query/commit/6a812e824697eea6264b7380ff2a5a084ae0ba60))
* **deps:** update dependency maven to v3.10.0 ([73efb84](https://github.com/knowledgepixels/nanopub-query/commit/73efb84769766466c9a7013d6123066f0892469b))
* **deps:** update vertx.version to v5.2.2 ([a054661](https://github.com/knowledgepixels/nanopub-query/commit/a054661e546939ac9109d87dad14f39139015710))

### Build and continuous integration

* **deps:** update actions/setup-java action to v6.1.0 ([1c2c113](https://github.com/knowledgepixels/nanopub-query/commit/1c2c1136466eb2e84acc979bf4834740cea8f23a))
* **deps:** update actions/setup-node action to v7.1.0 ([97ccccc](https://github.com/knowledgepixels/nanopub-query/commit/97cccccee05c26d2a620980d2c19018f91310466))

### General maintenance

* setting next snapshot version [skip ci] ([715aaff](https://github.com/knowledgepixels/nanopub-query/commit/715aaffa51ff588075430a395896e587e82da9f2))

## [1.28.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.28.1...nanopub-query-1.28.2) (2026-10-01)

### Dependency updates

* **core-deps:** update slf4j monorepo to v2.0.19 ([7318eb2](https://github.com/knowledgepixels/nanopub-query/commit/7318eb2d62f7b9b22fb2609196dae64ae701045e))
* **core-deps:** update slf4j monorepo to v2.0.20 ([9339d65](https://github.com/knowledgepixels/nanopub-query/commit/9339d655f4e7889b0b70568491ffbaf6a9237db0))
* **deps:** update vertx.version to v4.5.34 ([3dfcb12](https://github.com/knowledgepixels/nanopub-query/commit/3dfcb12f107aa791e3a439b0fe50703d9d073a20))

### Bug Fixes

* default RDF4J to 6.0.0-lmdbpool4; 6.1.0 regressed query planning ([b833529](https://github.com/knowledgepixels/nanopub-query/commit/b8335291d1a19743b3ca39540662184196303e1e)), closes [eclipse-rdf4j/rdf4j#6022](https://github.com/eclipse-rdf4j/rdf4j/issues/6022) [eclipse-rdf4j/rdf4j#5974](https://github.com/eclipse-rdf4j/rdf4j/issues/5974)
* make the TripleStore and TrustStateRegistry singletons thread-safe ([80bd566](https://github.com/knowledgepixels/nanopub-query/commit/80bd566b7450d7f05880107496854f7959d498c4))
* raise the default rdf4j read timeout from 10s to 30s ([516fe56](https://github.com/knowledgepixels/nanopub-query/commit/516fe56c43a189d2c3bbca429b82d09e0ca51c3d))
* **spaces:** gate invalidation checks on the delta and cap their server time ([536ad06](https://github.com/knowledgepixels/nanopub-query/commit/536ad06b92e583918382b90c6822f294282505c6))

### Documentation

* **ops:** operations guide for admins, rationale moved out of compose ([ca85773](https://github.com/knowledgepixels/nanopub-query/commit/ca8577324930695b08ce27397e831f31dad28ee5))
* **setup:** guidance for admins running their own instance ([8b40b0f](https://github.com/knowledgepixels/nanopub-query/commit/8b40b0fe8083a6944d783bb0186b9ac9b182b494)), closes [rdf4j#6022](https://github.com/knowledgepixels/rdf4j/issues/6022)

### Tests

* **deps:** update dependency org.mockito:mockito-core to v5.24.0 ([a9fc9f3](https://github.com/knowledgepixels/nanopub-query/commit/a9fc9f3ce9d3bca20c24122d63fe8ff368b9c737))

### Build and continuous integration

* **deps:** update actions/setup-java action to v6.0.1 ([b4b55b4](https://github.com/knowledgepixels/nanopub-query/commit/b4b55b438531219126326b3ba7d4ceac469d0441))
* **deps:** update dependency org.apache.maven.plugins:maven-compiler-plugin to v3.16.0 ([68a986a](https://github.com/knowledgepixels/nanopub-query/commit/68a986ad5a733540cf0cedafaa2786eccecff44c))
* **deps:** update dependency org.apache.maven.plugins:maven-surefire-plugin to v3.6.0 ([247c425](https://github.com/knowledgepixels/nanopub-query/commit/247c4255590eea6bc7f913ad1c81bea8ee001e49))
* **deps:** update dependency org.codehaus.mojo:exec-maven-plugin to v3.6.4 ([81fa5e0](https://github.com/knowledgepixels/nanopub-query/commit/81fa5e00e2a6b6322fbcdec1d588fd88e8904536))

### General maintenance

* setting next snapshot version [skip ci] ([f031504](https://github.com/knowledgepixels/nanopub-query/commit/f031504e1a5d6c13a8643408344f399d27a11b52))

## [1.28.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.28.0...nanopub-query-1.28.1) (2026-09-02)

### Dependency updates

* **core-deps:** update dependency org.nanopub:nanopub to v1.93.0 ([2d62a9d](https://github.com/knowledgepixels/nanopub-query/commit/2d62a9d4ad612a306057da385c59f336641d6667))
* **core-deps:** update dependency org.nanopub:nanopub to v1.94.0 ([5e7e9c8](https://github.com/knowledgepixels/nanopub-query/commit/5e7e9c8dafb66b16a0e8cc111be235d3647bbb0c))
* **deps:** update vertx.version to v4.5.33 ([70c7a4b](https://github.com/knowledgepixels/nanopub-query/commit/70c7a4bf8ce71a4900d341730215a60121bae64d))

### Bug Fixes

* disable LMDB value-cache eviction in new repo configs ([fbb3970](https://github.com/knowledgepixels/nanopub-query/commit/fbb3970d186782808022254f025d0e965f22b800)), closes [eclipse-rdf4j/rdf4j#5970](https://github.com/eclipse-rdf4j/rdf4j/issues/5970)

### General maintenance

* setting next snapshot version [skip ci] ([06c59a1](https://github.com/knowledgepixels/nanopub-query/commit/06c59a156ac227155bbdb42b34beee309e3b771e))

## [1.28.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.27.1...nanopub-query-1.28.0) (2026-08-30)

### Features

* make the rdf4j image repository configurable (RDF4J_IMAGE) ([cdf84fe](https://github.com/knowledgepixels/nanopub-query/commit/cdf84fef8b2ec6878c67796668945b8e447184bd))

### Dependency updates

* **core-deps:** update dependency org.nanopub:nanopub to v1.92.0 ([ddfc68b](https://github.com/knowledgepixels/nanopub-query/commit/ddfc68bf27058358470f56d2079a9b8795e68ed1))

### Bug Fixes

* skip stream entries whose content does not match their trusty URI ([0128a12](https://github.com/knowledgepixels/nanopub-query/commit/0128a1200e481420803fefd4de8a7a1f84bd4b74)), closes [knowledgepixels/nanopub-registry#164](https://github.com/knowledgepixels/nanopub-registry/issues/164) [#208](https://github.com/knowledgepixels/nanopub-query/issues/208)

### Build and continuous integration

* **deps:** update actions/setup-java action to v6 ([d8402b9](https://github.com/knowledgepixels/nanopub-query/commit/d8402b9bc093c2f74378b9899fcca5c059bc2cab))
* stop releases failing on issue references they cannot resolve ([75343a6](https://github.com/knowledgepixels/nanopub-query/commit/75343a654f5873f54266d867781ac1510c216275)), closes [eclipse-rdf4j/rdf4j#4775](https://github.com/eclipse-rdf4j/rdf4j/issues/4775) [knowledgepixels/nanopub-query#4775](https://github.com/knowledgepixels/nanopub-query/issues/4775) [eclipse-rdf4j/rdf4j#4775](https://github.com/eclipse-rdf4j/rdf4j/issues/4775)

### General maintenance

* setting next snapshot version [skip ci] ([0fce0e0](https://github.com/knowledgepixels/nanopub-query/commit/0fce0e0f11c9ff8c15f4bd166c7e086f454532db))

## [1.27.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.27.0...nanopub-query-1.27.1) (2026-08-24)

### Bug Fixes

* quiesce store writes before shutting down the store ([a82c5a9](https://github.com/knowledgepixels/nanopub-query/commit/a82c5a90e02ed9bb8ba5f31663308b17f9bbf90b)), closes [eclipse-rdf4j/rdf4j#4775](https://github.com/eclipse-rdf4j/rdf4j/issues/4775) [#139](https://github.com/knowledgepixels/nanopub-query/issues/139)

### General maintenance

* setting next snapshot version [skip ci] ([a4e757f](https://github.com/knowledgepixels/nanopub-query/commit/a4e757fe38f5fefa047a4f6cfe1c8cd0cb2fc4f6))

## [1.27.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.26.0...nanopub-query-1.27.0) (2026-08-24)

### Features

* **loader:** ignore content of a registry that flags itself as a test instance ([ca6f8c9](https://github.com/knowledgepixels/nanopub-query/commit/ca6f8c90db557fd72ad1b4f91192ba2593409144)), closes [#25](https://github.com/knowledgepixels/nanopub-query/issues/25)
* **spaces:** materialize introduced-but-unapproved accounts ([c81df9e](https://github.com/knowledgepixels/nanopub-query/commit/c81df9e3a9f22cf936ceac57963987a5d911ce97)), closes [#195](https://github.com/knowledgepixels/nanopub-query/issues/195)

### Bug Fixes

* **loader:** carry invalidator pubkey hash into shards in both load orders ([a14fa52](https://github.com/knowledgepixels/nanopub-query/commit/a14fa526427b3f56784183b6b31a67af1141e912)), closes [AuthorityResolver#samePublisherClause](https://github.com/knowledgepixels/AuthorityResolver/issues/samePublisherClause) [NanopubLoader#isShardedType](https://github.com/knowledgepixels/NanopubLoader/issues/isShardedType) [#14](https://github.com/knowledgepixels/nanopub-query/issues/14)

### Documentation

* **compose:** FORCE_RESYNC is for wiped/out-of-rotation instances only; counter rewind for bounded holes ([f6b8c5d](https://github.com/knowledgepixels/nanopub-query/commit/f6b8c5d425e00f93c9d78838be6d6ca3526cbbae))

### General maintenance

* setting next snapshot version [skip ci] ([3c16a43](https://github.com/knowledgepixels/nanopub-query/commit/3c16a434e63ee8bb1faf6c850ee4abdb9f035d77))

## [1.26.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.25.0...nanopub-query-1.26.0) (2026-08-21)

### Features

* inject server-side query timeout into proxied rdf4j requests ([986ecf9](https://github.com/knowledgepixels/nanopub-query/commit/986ecf96aee802af666f0752d25df9cc80a4b35d)), closes [5960/#4806](https://github.com/5960/nanopub-query/issues/4806)
* **loader:** reject npx:ProtectedNanopub nanopubs on non-local instances ([c606148](https://github.com/knowledgepixels/nanopub-query/commit/c606148412b431a06bdb1e67f230cb5d1e27bea8)), closes [#186](https://github.com/knowledgepixels/nanopub-query/issues/186)
* **trust:** materialize endorsement links from the trust state snapshot ([28c2ae7](https://github.com/knowledgepixels/nanopub-query/commit/28c2ae769fb3957bb63146efc9811450c049bc17)), closes [nanopub-registry#131](https://github.com/knowledgepixels/nanopub-registry/issues/131) [nanopub-registry#131](https://github.com/knowledgepixels/nanopub-registry/issues/131) [#184](https://github.com/knowledgepixels/nanopub-query/issues/184) [#184](https://github.com/knowledgepixels/nanopub-query/issues/184)
* wire FORCE_RESYNC through compose as a one-shot repair switch ([72a46ef](https://github.com/knowledgepixels/nanopub-query/commit/72a46ef45fe9a4768ee1e2feab8135386e793d85))

### Bug Fixes

* cap default maxThreads under LMDB's 256-reader hardcap ([1af528d](https://github.com/knowledgepixels/nanopub-query/commit/1af528d23065a671903d7e39bd4069b7978ac901)), closes [PR#5974](https://github.com/knowledgepixels/PR/issues/5974)
* Log Failed Query Requests in MainVerticle ([b27aeb9](https://github.com/knowledgepixels/nanopub-query/commit/b27aeb9ed386af2ecc999052463e09f578e395b8))
* make the maxThreads sed idempotent; it crash-looped kpxl ([6ecff68](https://github.com/knowledgepixels/nanopub-query/commit/6ecff6839fa6828e0c3aba6366f3b0d332541b2c))
* raise federation pool here too; the 60 cap deadlocked rdf4j ([81a3644](https://github.com/knowledgepixels/nanopub-query/commit/81a3644780f037acbd0d0c059dc0e8c55e9f1e1e))

### Documentation

* confirm 6.0.0 fixes the crash loop over a full 23h ([1388338](https://github.com/knowledgepixels/nanopub-query/commit/1388338b6ffd88bddd052d4a9a6fea98c8411f27))
* **notes:** the DB archive is per-instance and per-rdf4j-version ([14f30fb](https://github.com/knowledgepixels/nanopub-query/commit/14f30fbc61c56096d428776fcddf73c970d5dfe3))
* rdf4j 6.0.0 stops the malloc crash loop (measured) ([d9453b2](https://github.com/knowledgepixels/nanopub-query/commit/d9453b26376e169d47e59f8040a763f21b4306f2))
* record pre-migration baseline for the rdf4j 6.0.0 test ([9ce5d18](https://github.com/knowledgepixels/nanopub-query/commit/9ce5d18831394c61a2c3717e71b3a0b44dc54fea)), closes [nanopub-infrastructure#34](https://github.com/knowledgepixels/nanopub-infrastructure/issues/34)

### General maintenance

* setting next snapshot version [skip ci] ([8f13fa9](https://github.com/knowledgepixels/nanopub-query/commit/8f13fa970bc284c67294b6fef1a77bc4e445afa6))

## [1.25.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.24.2...nanopub-query-1.25.0) (2026-08-12)

### Features

* **rdf4j:** upgrade server image to 6.0.0 (requires store wipe + re-ingest) ([cc3c9ff](https://github.com/knowledgepixels/nanopub-query/commit/cc3c9ff12dc3df2c35a3d82d0b52a2eb91655a70)), closes [eclipse-rdf4j/rdf4j#5970](https://github.com/eclipse-rdf4j/rdf4j/issues/5970)
* **scripts:** add fleet-wide meta/full consistency check ([6aa781b](https://github.com/knowledgepixels/nanopub-query/commit/6aa781be449f4b6ec280f245caaa123223222b25))

### Bug Fixes

* **loader:** refuse empty repo-status reads instead of resetting the count chain ([290e60f](https://github.com/knowledgepixels/nanopub-query/commit/290e60f190d276ef5419d3edca90be861c6ba86b)), closes [#142](https://github.com/knowledgepixels/nanopub-query/issues/142)
* **store:** drop SERIALIZABLE isolation from all remaining writers ([6356f82](https://github.com/knowledgepixels/nanopub-query/commit/6356f824b4d6b52ef8f6b7076f738c13a0b7c530)), closes [eclipse-rdf4j/rdf4j#5970](https://github.com/eclipse-rdf4j/rdf4j/issues/5970) [#5817](https://github.com/knowledgepixels/nanopub-query/issues/5817) [#139](https://github.com/knowledgepixels/nanopub-query/issues/139) [NanopubLoader#repoWriteLocks](https://github.com/knowledgepixels/NanopubLoader/issues/repoWriteLocks)

### General maintenance

* setting next snapshot version [skip ci] ([61f119a](https://github.com/knowledgepixels/nanopub-query/commit/61f119a122fdca19f19ce19261410dd9f2af0b10))

## [1.24.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.24.1...nanopub-query-1.24.2) (2026-08-11)

### Dependency updates

* **core-deps:** update dependency org.eclipse.rdf4j:rdf4j-bom to v5.3.2 ([f060179](https://github.com/knowledgepixels/nanopub-query/commit/f060179f7de892fc8e2c9c2381c75d016d9991c3))
* **core-deps:** update dependency org.junit:junit-bom to v6.1.3 ([f1e1b03](https://github.com/knowledgepixels/nanopub-query/commit/f1e1b0309ebc1994ff4a1cdeee34f7d812c5921e))
* **core-deps:** update slf4j monorepo to v2.0.18 ([e18c08c](https://github.com/knowledgepixels/nanopub-query/commit/e18c08c1511fdbf1ebe97c37e52dbeb96861d54a))
* **deps:** update eclipse/rdf4j-workbench docker tag to v6 ([edde1a4](https://github.com/knowledgepixels/nanopub-query/commit/edde1a4cb84468838db75df0cb3c1bb4f44c95b9))
* **deps:** update vertx.version to v4.5.32 ([f9c90aa](https://github.com/knowledgepixels/nanopub-query/commit/f9c90aafa1f03f5aa9db280ebc7dddd7210436fe))

### Bug Fixes

* **nginx:** restrict /repo to read-only methods ([6446cae](https://github.com/knowledgepixels/nanopub-query/commit/6446cae3ffef5f807bc01bf4f0a177ebd8c643e6))
* **openapi:** avoid YAML anchors in parameter schemas ([#50](https://github.com/knowledgepixels/nanopub-query/issues/50)) ([f846a9e](https://github.com/knowledgepixels/nanopub-query/commit/f846a9e4ddb4a5e12a20362377225eb3d0172f39))
* **rdf4j:** bind port to localhost ([e282fbf](https://github.com/knowledgepixels/nanopub-query/commit/e282fbfcd337b9d7eb9a360378e6b366923f2c59))
* **rdf4j:** pin server image to 5.3.2, hold renovate below 6.x ([98754a9](https://github.com/knowledgepixels/nanopub-query/commit/98754a9b70fba0fd28130d299dfad9228768631d)), closes [#179](https://github.com/knowledgepixels/nanopub-query/issues/179)

### Tests

* add in-memory triple store harness ([adfe694](https://github.com/knowledgepixels/nanopub-query/commit/adfe6941cc78399e215b575866578f3b056a042e))
* **spaces:** cover the AuthorityResolver materialization pipeline ([6bb5971](https://github.com/knowledgepixels/nanopub-query/commit/6bb5971c3dce75884cf612d543e1bf4e9ea684ba))
* **spaces:** realign read-helper tests with the fail-loud build guards ([0022f04](https://github.com/knowledgepixels/nanopub-query/commit/0022f044904aa6c02f859c598742b3b29c4bb60f)), closes [#159](https://github.com/knowledgepixels/nanopub-query/issues/159)
* **trust-state:** cover loader fetch, materialization and bootstrap ([3540655](https://github.com/knowledgepixels/nanopub-query/commit/35406551ed67d39d6fd86d65493ee11350e0a8d5))
* **trust-state:** cover snapshot extended-JSON parsing ([345723a](https://github.com/knowledgepixels/nanopub-query/commit/345723a997828027f0b8e926a27193ce60fb1786))

### Build and continuous integration

* **deps:** lock file maintenance ([ec2a7ad](https://github.com/knowledgepixels/nanopub-query/commit/ec2a7ad38dc2e99e8e70f3e3c982fb708758153c))
* **deps:** update actions/checkout action to v7.0.1 ([80e2513](https://github.com/knowledgepixels/nanopub-query/commit/80e251362f33a89f6ba4662e4821be5e3f1cb4b1))
* **deps:** update actions/setup-java action to v5.7.0 ([b96123c](https://github.com/knowledgepixels/nanopub-query/commit/b96123c7b2d112bb886e584cb49cfe8d906363f9))
* **deps:** update actions/setup-node action to v7 ([b06784a](https://github.com/knowledgepixels/nanopub-query/commit/b06784a83fea5a4af5d8d58a36595d8235a17b83))
* **deps:** update coverallsapp/github-action action to v2.3.8 ([e8ed5be](https://github.com/knowledgepixels/nanopub-query/commit/e8ed5be8e9eccf06ca17f245933f293b2a87d45d))
* **deps:** update dependency com.google.cloud.tools:jib-maven-plugin to v3.5.2 ([d41e9cb](https://github.com/knowledgepixels/nanopub-query/commit/d41e9cb680707fd30da2675c443989397a739cfc))
* **deps:** update dependency node to v24.19.0 ([0f1a7ad](https://github.com/knowledgepixels/nanopub-query/commit/0f1a7ade938f00e8992e414cdd438df561a2c2a1))
* **deps:** update dependency org.apache.maven.plugins:maven-surefire-plugin to v3.5.6 ([324d060](https://github.com/knowledgepixels/nanopub-query/commit/324d060ef81464fc7d4eeb892322f792ec0aaefe))
* **release:** update Node.js to v24.11.1 ([c19eb6a](https://github.com/knowledgepixels/nanopub-query/commit/c19eb6ad60cc746f587bf7620e64980839b32952))

### General maintenance

* **renovate:** add configuration ([e11d413](https://github.com/knowledgepixels/nanopub-query/commit/e11d4136521c28a86e8023bd5921996a0c6a83c4))
* setting next snapshot version [skip ci] ([a66b3f0](https://github.com/knowledgepixels/nanopub-query/commit/a66b3f0797440d8ceb946a785a0d54748c6437d6))

### Style improvements

* **trust-state:** apply IDE formatting to TrustStateLoader ([73c19de](https://github.com/knowledgepixels/nanopub-query/commit/73c19de6eb051ae787e9ebb64305b1f645c31b83))

### Refactoring

* **trust-state:** extract HTTP GET seam in TrustStateLoader ([6b245d3](https://github.com/knowledgepixels/nanopub-query/commit/6b245d308dcd92e40fe34f155545d8769002a6d8))

## [1.24.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.24.0...nanopub-query-1.24.1) (2026-08-05)

### Bug Fixes

* **headers:** stop blocking the event loop on a cold header cache ([e7106b1](https://github.com/knowledgepixels/nanopub-query/commit/e7106b1db6990cca87eedbc63fcc393616b759d9))
* **loader:** keep the liveness and registry-count headers honest during a resync ([6c69d5c](https://github.com/knowledgepixels/nanopub-query/commit/6c69d5ca1591f12c68474866e7c6349fe84c3feb)), closes [#158](https://github.com/knowledgepixels/nanopub-query/issues/158)
* **loader:** only report liveness after RDF4J has actually answered ([b52165c](https://github.com/knowledgepixels/nanopub-query/commit/b52165c8c6b1727554374acf410737efd269e30c))
* **rdf4j:** clear the ready marker at container start ([7f27c52](https://github.com/knowledgepixels/nanopub-query/commit/7f27c52dedcf5df6fbe8910da742417d6a24abb4))
* **rdf4j:** exit the JVM on OOM instead of wedging forever ([e7dafb6](https://github.com/knowledgepixels/nanopub-query/commit/e7dafb6bc12c9ad6e323afed4ed19cf4eb12cc90)), closes [#142](https://github.com/knowledgepixels/nanopub-query/issues/142)
* **rdf4j:** forward SIGTERM to the JVM so shutdowns are graceful ([29cd93d](https://github.com/knowledgepixels/nanopub-query/commit/29cd93d6b89dc60dd65dd6d3cd3cf7ac89a4414c))
* **rdf4j:** print lock owners in thread dumps ([80608a8](https://github.com/knowledgepixels/nanopub-query/commit/80608a8faed226fa5986aed9d9428218a452b719))
* **rdf4j:** stop the healthcheck from killing Tomcat by default ([1f53a6b](https://github.com/knowledgepixels/nanopub-query/commit/1f53a6bd9bd645a826c395ad61d85d78db01dc81)), closes [#142](https://github.com/knowledgepixels/nanopub-query/issues/142) [#5807](https://github.com/knowledgepixels/nanopub-query/issues/5807)
* **spaces:** never publish a space-state build made from failed reads ([d6fbc66](https://github.com/knowledgepixels/nanopub-query/commit/d6fbc66f210de614fe9b0a25ea53bd907daed2ec))
* **spaces:** only withhold an empty build when the emptiness cannot be true ([9b6c821](https://github.com/knowledgepixels/nanopub-query/commit/9b6c821249aabdcc3936ac05bc6e0785ed3bf44e)), closes [nanopub-registry#60](https://github.com/knowledgepixels/nanopub-registry/issues/60)

### Performance improvements

* **loader:** serialise repo writes with a lock instead of SERIALIZABLE ([f82ea88](https://github.com/knowledgepixels/nanopub-query/commit/f82ea88bc0e27c8b0a0364529fa4436930614238)), closes [#139](https://github.com/knowledgepixels/nanopub-query/issues/139)

### General maintenance

* setting next snapshot version [skip ci] ([8d028f8](https://github.com/knowledgepixels/nanopub-query/commit/8d028f848c34baa2006f652bea5f0261af379b3e))

## [1.24.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.23.0...nanopub-query-1.24.0) (2026-07-31)

### Features

* **headers:** expose loader liveness as a response header ([08576ca](https://github.com/knowledgepixels/nanopub-query/commit/08576ca4ea5b3c6c5aec0877b3de919e004addd2))
* **metrics:** add loader sync-lag gauge and ship alerting rules ([9fdd5fe](https://github.com/knowledgepixels/nanopub-query/commit/9fdd5fed9178505ba3c4e113de58c18e060b1f71))

### Bug Fixes

* **logging:** default to info and silence HTTP wire logging ([8e6c733](https://github.com/knowledgepixels/nanopub-query/commit/8e6c7332c227cf0ae1572a549f8cb50c6d767b01))
* **status:** open a fresh admin-repo connection per transaction ([be03732](https://github.com/knowledgepixels/nanopub-query/commit/be03732b0294606fb3a561341e9a8507852fe610))
* **status:** persist state before adopting it in memory ([1217e52](https://github.com/knowledgepixels/nanopub-query/commit/1217e529f36106849f74d5a3a84865f53796198a))

### General maintenance

* setting next snapshot version [skip ci] ([426ffcd](https://github.com/knowledgepixels/nanopub-query/commit/426ffcdd2291cea480f6e4cf07ded9ec03097f45))

## [1.23.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.22.0...nanopub-query-1.23.0) (2026-07-29)

### Features

* **reconciler:** retro pass re-verifying the trailing 24h window ([#142](https://github.com/knowledgepixels/nanopub-query/issues/142)) ([47e32b1](https://github.com/knowledgepixels/nanopub-query/commit/47e32b14b5122fc6d9a94164db88d994c37d63d1))

### Bug Fixes

* **rdf4j:** graceful-stop window and restart backoff in healthcheck ([851ceb6](https://github.com/knowledgepixels/nanopub-query/commit/851ceb6895a2ac03b607a95391c0baf427e9073b))

### General maintenance

* **rdf4j:** bump rdf4j-workbench to 5.3.2 ([a436bec](https://github.com/knowledgepixels/nanopub-query/commit/a436bec7b88bb08e502b2ff0b231e3749a5f2ef7)), closes [rdf4j#5807](https://github.com/knowledgepixels/rdf4j/issues/5807) [#142](https://github.com/knowledgepixels/nanopub-query/issues/142)
* setting next snapshot version [skip ci] ([21a711c](https://github.com/knowledgepixels/nanopub-query/commit/21a711c5dabfccbef618e4e852951b64b2147311))

## [1.22.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.21.0...nanopub-query-1.22.0) (2026-07-29)

### Features

* **api:** route federated SERVICE traffic in-cluster via NANOPUB_QUERY_INTERNAL_URL ([2f389e1](https://github.com/knowledgepixels/nanopub-query/commit/2f389e1850475a58e55f4126caed850ab6336a0c))

### General maintenance

* **scripts:** add set-reconciliation-checkpoint.sh ops script ([af09f31](https://github.com/knowledgepixels/nanopub-query/commit/af09f3167de3cf1cb259c0e719f7bde0d3efa20a)), closes [139/#142](https://github.com/139/nanopub-query/issues/142)
* setting next snapshot version [skip ci] ([bebe00a](https://github.com/knowledgepixels/nanopub-query/commit/bebe00a9ceed018f2f70fc39683dbfb5abde09de))

## [1.21.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.20.0...nanopub-query-1.21.0) (2026-07-29)

### Features

* **loader:** periodic shard-consistency sweep to detect and repair missing shard writes ([#139](https://github.com/knowledgepixels/nanopub-query/issues/139)) ([be9478d](https://github.com/knowledgepixels/nanopub-query/commit/be9478d3d1ad7593d70a25b54b3e4ebbb0349087))
* **reconciler:** meta-stamp completion gate and 5-minute sweep cadence ([1fa1045](https://github.com/knowledgepixels/nanopub-query/commit/1fa1045cf65774d96aeeecb8e4384f2bf84e4de3))

### Dependency updates

* **core-deps:** update org.nanopub:nanopub dependency to v1.91.0 ([674f8f5](https://github.com/knowledgepixels/nanopub-query/commit/674f8f593ac1cbd772093397b44cade461ade6c3))

### Bug Fixes

* **rdf4j:** healthcheck probe for wedged federation pool with auto-restart ([5b02dea](https://github.com/knowledgepixels/nanopub-query/commit/5b02deab86bf5138557028577f71f7bbbe0958c6))
* **rdf4j:** raise federation HTTP pool limits to prevent /api starvation ([4375573](https://github.com/knowledgepixels/nanopub-query/commit/4375573847afed78111171d9957cd0ff3873eeda))

### General maintenance

* setting next snapshot version [skip ci] ([f3e0ac6](https://github.com/knowledgepixels/nanopub-query/commit/f3e0ac6608503d43b0ccd48ef76c87bc8dee5573))

## [1.20.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.19.1...nanopub-query-1.20.0) (2026-07-02)

### Features

* **spaces:** resolve role-predicate direction from pubinfo pins ([#136](https://github.com/knowledgepixels/nanopub-query/issues/136) Part B) ([5116bfa](https://github.com/knowledgepixels/nanopub-query/commit/5116bfac83e1fdeafac5fc3f87fdeef66735e0f2))

### Bug Fixes

* **spaces:** classify gen:hasMaintainer as INVERSE role predicate ([#136](https://github.com/knowledgepixels/nanopub-query/issues/136)) ([e3ffd81](https://github.com/knowledgepixels/nanopub-query/commit/e3ffd815201b257f5051c0f816f702336e74a4b7))

### Documentation

* design for pinning role-predicate direction in role-assigning nanopubs ([6539015](https://github.com/knowledgepixels/nanopub-query/commit/6539015c0bd1f738eb1f21701f5784c366149006)), closes [#136](https://github.com/knowledgepixels/nanopub-query/issues/136)
* lock in decisions for role-direction-pinning design ([267973d](https://github.com/knowledgepixels/nanopub-query/commit/267973dacd7648edc9e10e9b3f4012db2f2d3e2d))

### General maintenance

* setting next snapshot version [skip ci] ([94a26f6](https://github.com/knowledgepixels/nanopub-query/commit/94a26f6ccc1ad40f8e90a5282dadb91f24265eb5))

## [1.19.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.19.0...nanopub-query-1.19.1) (2026-06-30)

### Bug Fixes

* **triplestore:** defer repo-cache eviction shutdown and pin hot repos ([b842064](https://github.com/knowledgepixels/nanopub-query/commit/b842064b8c1122753855c0255dcc35e7443477bf))

### Documentation

* update live instance list in README ([d59621a](https://github.com/knowledgepixels/nanopub-query/commit/d59621ae9a3feae6fed2ba3e444036a84f73f365))

### General maintenance

* setting next snapshot version [skip ci] ([ae15437](https://github.com/knowledgepixels/nanopub-query/commit/ae15437c54b190b3095258b9fe8410a46633a4b9))

## [1.19.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.18.0...nanopub-query-1.19.0) (2026-06-26)

### Features

* **spaces:** revoke & re-assign space roles (authorization-scoped latest-wins) ([#129](https://github.com/knowledgepixels/nanopub-query/issues/129)) ([db7b0fd](https://github.com/knowledgepixels/nanopub-query/commit/db7b0fdbb5873795636e8187f054a87e69f50106)), closes [#302](https://github.com/knowledgepixels/nanopub-query/issues/302)

### Build and continuous integration

* **deps:** update actions/checkout action to v7.0.0 ([1a1bbea](https://github.com/knowledgepixels/nanopub-query/commit/1a1bbea884ad044a74144330c5cf582e335209bd))
* **deps:** update actions/setup-java action to v5.3.0 ([dcef619](https://github.com/knowledgepixels/nanopub-query/commit/dcef619eb03c56673ce59d279ec3fc65922c2139))
* **deps:** update actions/setup-node action to v6.4.0 ([9f9fce8](https://github.com/knowledgepixels/nanopub-query/commit/9f9fce86232182c5b3a70f88ba3b8aac99e11ae7))

### General maintenance

* setting next snapshot version [skip ci] ([08eb084](https://github.com/knowledgepixels/nanopub-query/commit/08eb0841032d7b05e7f7f3fec4e28155c6bf99cb))

### Refactoring

* **deps:** move versions into properties section ([3f26627](https://github.com/knowledgepixels/nanopub-query/commit/3f266270d3b56ccefa970bb5368bcaf96d6d86d6))

## [1.18.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.17.3...nanopub-query-1.18.0) (2026-06-25)

### Features

* **spaces:** materialize uniform ref-valued hasGoverningSpaceRef edge ([#130](https://github.com/knowledgepixels/nanopub-query/issues/130)) ([8842cd8](https://github.com/knowledgepixels/nanopub-query/commit/8842cd852bf8b9e35f9df6a7552ceebb2920e0ed)), closes [#125](https://github.com/knowledgepixels/nanopub-query/issues/125) [#5](https://github.com/knowledgepixels/nanopub-query/issues/5) [#125](https://github.com/knowledgepixels/nanopub-query/issues/125)

### Bug Fixes

* **spaces:** clean up convenience structural edges on invalidation ([#125](https://github.com/knowledgepixels/nanopub-query/issues/125) finding [#5](https://github.com/knowledgepixels/nanopub-query/issues/5)) ([75bf767](https://github.com/knowledgepixels/nanopub-query/commit/75bf76769a892b3340a6e8aa7ed386bdfa905cc7))
* **trust:** mirror authorizing introNanopub onto AccountState ([#125](https://github.com/knowledgepixels/nanopub-query/issues/125) finding [#4](https://github.com/knowledgepixels/nanopub-query/issues/4)) ([2cb1361](https://github.com/knowledgepixels/nanopub-query/commit/2cb13611da1f2317a037c7d4bfd5ab0cb742b26f)), closes [117/#118](https://github.com/117/nanopub-query/issues/118)

### Build and continuous integration

* **deps:** lock file maintenance ([3fd7f6a](https://github.com/knowledgepixels/nanopub-query/commit/3fd7f6aaa489c96f14e3aeb7c29c6300bf888f07))

### General maintenance

* setting next snapshot version [skip ci] ([3da282a](https://github.com/knowledgepixels/nanopub-query/commit/3da282af66f55e23c868e7424caf44ccf57f2efe))

## [1.17.3](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.17.2...nanopub-query-1.17.3) (2026-06-23)

### Bug Fixes

* **spaces:** stamp npa:hasRoleType gen:AdminRole on admin RoleInstantiations ([f39c82d](https://github.com/knowledgepixels/nanopub-query/commit/f39c82db3ed180a468d3900051626a748ee8a753)), closes [#125](https://github.com/knowledgepixels/nanopub-query/issues/125)

### General maintenance

* setting next snapshot version [skip ci] ([716bec6](https://github.com/knowledgepixels/nanopub-query/commit/716bec6e26ab64c3dc97996033ef221a46518eb8))

## [1.17.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.17.1...nanopub-query-1.17.2) (2026-06-23)

### Bug Fixes

* **spaces:** persist role tier + role IRI on non-admin RoleInstantiation rows ([00dd96f](https://github.com/knowledgepixels/nanopub-query/commit/00dd96fb193852c35d80c13938546c606a4f2601)), closes [#125](https://github.com/knowledgepixels/nanopub-query/issues/125)

### General maintenance

* setting next snapshot version [skip ci] ([b368e72](https://github.com/knowledgepixels/nanopub-query/commit/b368e72633504e6ba18b7278fbf26bd1492f84e8))

## [1.17.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.17.0...nanopub-query-1.17.1) (2026-06-23)

### Bug Fixes

* **spaces:** resolve custom role-predicate direction+tier from the role declaration ([d674ed9](https://github.com/knowledgepixels/nanopub-query/commit/d674ed98e56b0d57e8d4d364e5b309a553a6cdf3))

### General maintenance

* setting next snapshot version [skip ci] ([494420a](https://github.com/knowledgepixels/nanopub-query/commit/494420a3b9cd32ae9434f1c23fe369ece5d50ba0))

## [1.17.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.16.0...nanopub-query-1.17.0) (2026-06-19)

### Features

* **spaces:** ref-scope preset-assignment listing ([#122](https://github.com/knowledgepixels/nanopub-query/issues/122)) ([92b27bf](https://github.com/knowledgepixels/nanopub-query/commit/92b27bf88f5f367e3e1b9917b328f102dd9359cb))
* **spaces:** resolve owl:sameAs aliases in role + preset assignment tiers ([e8b6c3c](https://github.com/knowledgepixels/nanopub-query/commit/e8b6c3cfa4aec7908825bef0e81482b82e41aacd)), closes [#113](https://github.com/knowledgepixels/nanopub-query/issues/113) [#113](https://github.com/knowledgepixels/nanopub-query/issues/113)

### Bug Fixes

* **spaces:** gate invalidations on same publisher ([#112](https://github.com/knowledgepixels/nanopub-query/issues/112)) ([254aa60](https://github.com/knowledgepixels/nanopub-query/commit/254aa604ef878514dbbda5a92e38f8876bf5354a)), closes [#110](https://github.com/knowledgepixels/nanopub-query/issues/110)
* **spaces:** stop consulting role-declaration invalidation in role tiers ([5990b3e](https://github.com/knowledgepixels/nanopub-query/commit/5990b3ed1360a968b0d3af87d88a78a5c88f8ff3)), closes [#110-class](https://github.com/knowledgepixels/nanopub-query/issues/110-class)

### General maintenance

* setting next snapshot version [skip ci] ([20265e5](https://github.com/knowledgepixels/nanopub-query/commit/20265e5e0a780abd96de720fdcd9348bc84ed2f9))

## [1.16.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.15.1...nanopub-query-1.16.0) (2026-06-15)

### Features

* **spaces:** materialize preset-bundled roles as validated attachments ([72cdd42](https://github.com/knowledgepixels/nanopub-query/commit/72cdd420f3739bdc25ec04d653c332d8ca39e1ff)), closes [#302](https://github.com/knowledgepixels/nanopub-query/issues/302) [#113-class](https://github.com/knowledgepixels/nanopub-query/issues/113-class)

### General maintenance

* setting next snapshot version [skip ci] ([3099449](https://github.com/knowledgepixels/nanopub-query/commit/30994496829ff4c3deae3a9c96adcf597e13005a))

### Refactoring

* **NanopubLoader:** enhance logging messages for clarity and consistency ([8f8962b](https://github.com/knowledgepixels/nanopub-query/commit/8f8962bf264d9933d28621707ad0cbd4f51a8bf3))

## [1.15.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.15.0...nanopub-query-1.15.1) (2026-06-13)

### Bug Fixes

* **spaces:** Phase 1.5 — IRI-valued dual-emit on structural-edge tiers ([193098b](https://github.com/knowledgepixels/nanopub-query/commit/193098b997e4f0c174d2db558b8959a2a4b25ba9)), closes [#119](https://github.com/knowledgepixels/nanopub-query/issues/119)

### General maintenance

* setting next snapshot version [skip ci] ([0702817](https://github.com/knowledgepixels/nanopub-query/commit/070281773141fdb998f6a7e5acf2b21bc21e5009))

## [1.15.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.14.4...nanopub-query-1.15.0) (2026-06-12)

### Features

* **spaces:** Phase 0 — ref-key the admin tier + unblock execution tests ([9371caa](https://github.com/knowledgepixels/nanopub-query/commit/9371caa48f3a953e2d00d9381efc16560d70c721))
* **spaces:** Phase 1 — ref-key the remaining authority tiers ([fa1cbdc](https://github.com/knowledgepixels/nanopub-query/commit/fa1cbdc82d935d615621325d39116fe5ca16f90b))

### Dependency updates

* **core-deps:** update org.nanopub:nanopub to v1.90.0 ([330cf9e](https://github.com/knowledgepixels/nanopub-query/commit/330cf9e733e8f60d8dbe095d1857f1f7b1239384))
* **deps:** update dependency maven to v3.9.16 ([9af7461](https://github.com/knowledgepixels/nanopub-query/commit/9af746184fbcf1697d128f568465f79a64cf8cf2))
* **deps:** update junit-jupiter.version to v6.1.0 ([f31d9f2](https://github.com/knowledgepixels/nanopub-query/commit/f31d9f24badd06168831f91f93d0ca5e5940e837))
* **deps:** update release dependencies to latest version ([601c573](https://github.com/knowledgepixels/nanopub-query/commit/601c573a6b95c7ea50d7e7bb6e140e3de967ee96))

### Bug Fixes

* **deps:** restore commons-logging at runtime via jcl-over-slf4j bridge ([c88858b](https://github.com/knowledgepixels/nanopub-query/commit/c88858b920b2042e0150769fc21457a398198b5b))
* **env:** read environment via System.getenv instead of forking a subprocess ([4ded0e3](https://github.com/knowledgepixels/nanopub-query/commit/4ded0e3c27a8c61d86b1c8b0003268d0558581c9)), closes [#117](https://github.com/knowledgepixels/nanopub-query/issues/117) [#117](https://github.com/knowledgepixels/nanopub-query/issues/117)

### Tests

* **deps:** add junit-bom dependency and simplify junit-jupiter dependencies ([892117b](https://github.com/knowledgepixels/nanopub-query/commit/892117b5d5cfc38cd6d9df5f1c8ebf1ec0084621))
* **env:** mock the getRawEnv seam instead of getProcEnvironment ([7178e33](https://github.com/knowledgepixels/nanopub-query/commit/7178e3327e6dbe667c6b04eb22b389441b227704))

### Build and continuous integration

* **deps:** update actions/checkout action to v6.0.3 ([9cc97c6](https://github.com/knowledgepixels/nanopub-query/commit/9cc97c684f81ebad73b0016eb725dcb696f9c87e))
* **deps:** update actions/setup-java action to v5.2.0 ([6bbc2d5](https://github.com/knowledgepixels/nanopub-query/commit/6bbc2d5beb0a6426207d7764890f5f1a273a5690))
* **deps:** update jacoco.version to v0.8.15 ([e100dd0](https://github.com/knowledgepixels/nanopub-query/commit/e100dd0aaeb6da6551ac5c810ec68796ce2a3b87))

### General maintenance

* setting next snapshot version [skip ci] ([e8a0da3](https://github.com/knowledgepixels/nanopub-query/commit/e8a0da3fcd032c2852d1627545cffc61beed166c))

### Refactoring

* **logging:** replace 'log' with 'logger' for consistency across classes and improve logs in general ([7b2f5ac](https://github.com/knowledgepixels/nanopub-query/commit/7b2f5acea7300506653e2528976a91f163c0459d))

## [1.14.4](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.14.3...nanopub-query-1.14.4) (2026-05-27)

### Bug Fixes

* **spaces:** honor owl:sameAs space aliases in /repo/spaces materializer ([#113](https://github.com/knowledgepixels/nanopub-query/issues/113)) ([782743b](https://github.com/knowledgepixels/nanopub-query/commit/782743b11819806dd11cdee32c31f9cc9f7f6fad))
* **spaces:** ingest gen:hasGuest / gen:hasHost member RIs ([#114](https://github.com/knowledgepixels/nanopub-query/issues/114)) ([0f7a8ad](https://github.com/knowledgepixels/nanopub-query/commit/0f7a8ad8270c3af312087e4465c2027b7795d496))

### General maintenance

* setting next snapshot version [skip ci] ([b0fa01f](https://github.com/knowledgepixels/nanopub-query/commit/b0fa01f720cfb26eb6c7bc80f1e309e31f8cb2bc))

## [1.14.3](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.14.2...nanopub-query-1.14.3) (2026-05-26)

### Bug Fixes

* **AuthorityResolver:** keep admin seed alive across root-def supersession ([#110](https://github.com/knowledgepixels/nanopub-query/issues/110)) ([7659017](https://github.com/knowledgepixels/nanopub-query/commit/76590179a6fddec776cf2dc0ddb52fc7888429cd))

### General maintenance

* setting next snapshot version [skip ci] ([eac158e](https://github.com/knowledgepixels/nanopub-query/commit/eac158e55243f5ee852ca7579f3a0f438712f316))

## [1.14.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.14.1...nanopub-query-1.14.2) (2026-05-24)

### Bug Fixes

* **SpacesExtractor:** emit inline non-hasAdmin role RIs from gen:Space ([0dd70bc](https://github.com/knowledgepixels/nanopub-query/commit/0dd70bc477e3f51324161617bb1ccad3bb2afa37)), closes [knowledgepixels/nanodash#468](https://github.com/knowledgepixels/nanodash/issues/468)

### Documentation

* add sparql-quirks.md with the GRAPH/OPTIONAL gotcha ([1eff821](https://github.com/knowledgepixels/nanopub-query/commit/1eff821597f084c4454e807a9e2d0d6fb689972c)), closes [knowledgepixels/nanodash#468](https://github.com/knowledgepixels/nanodash/issues/468)
* **spaces:** correct npa:RoleAssignment → gen:RoleAssignment in prose ([bdc5a77](https://github.com/knowledgepixels/nanopub-query/commit/bdc5a77d69340d37930aeca3d1b51fd172822997))
* **sparql-quirks:** note the pointer-pattern planner blow-up ([c63fbc9](https://github.com/knowledgepixels/nanopub-query/commit/c63fbc9f462f2f3aaf6e34d1c6ff7218b8558e35))

### General maintenance

* setting next snapshot version [skip ci] ([7b589da](https://github.com/knowledgepixels/nanopub-query/commit/7b589daf97cc0bd40324e0f38b536e6a740fc266))

### Refactoring

* **GrlcSpec:** delegate parsing/expansion to QueryTemplate from nanopub-java 1.89.0 ([c7b82a8](https://github.com/knowledgepixels/nanopub-query/commit/c7b82a8e1edb1511e2fd16065628314314284409))

## [1.14.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.14.0...nanopub-query-1.14.1) (2026-05-21)

### Bug Fixes

* **NanopubLoader:** narrow spaces-repo load gate to space-relevant nanopubs and their invalidators ([71ea9e1](https://github.com/knowledgepixels/nanopub-query/commit/71ea9e1635d45bacba4a1b83d66e49c71372d461)), closes [#103](https://github.com/knowledgepixels/nanopub-query/issues/103)

### General maintenance

* setting next snapshot version [skip ci] ([d88f78e](https://github.com/knowledgepixels/nanopub-query/commit/d88f78e16e19e259c7f2aa4c16055f9b84ae7ef8))

## [1.14.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.13.1...nanopub-query-1.14.0) (2026-05-20)

### Features

* **headers:** expose Nanopub-Query-Loaded-Nanopub-Checksum and source count from meta ([faa3298](https://github.com/knowledgepixels/nanopub-query/commit/faa3298836f5d82eeb6adf34779bd9bac765207a))
* **NanopubLoader:** index retractions under invalidated nanopub's types with full content ([09eeb32](https://github.com/knowledgepixels/nanopub-query/commit/09eeb32c7d97da1571b050c7a8d4d2a04d36c434)), closes [Utils#defaultQuery](https://github.com/knowledgepixels/Utils/issues/defaultQuery)

### General maintenance

* setting next snapshot version [skip ci] ([0147430](https://github.com/knowledgepixels/nanopub-query/commit/014743049d73b049f276934ef7f766930ba28674))

## [1.13.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.13.0...nanopub-query-1.13.1) (2026-05-19)

### Bug Fixes

* **AuthorityResolver:** join raw npx:invalidates so materialiser is symmetric in load order ([68d6149](https://github.com/knowledgepixels/nanopub-query/commit/68d6149b647b67a2aae15f45e79c5f1b3f1c4c12))
* **NanopubLoader:** trigger spaces-repo write for pure-retraction nanopubs too ([e10c355](https://github.com/knowledgepixels/nanopub-query/commit/e10c3555a694a28d815d50e6a593edc14b3290a0))

### General maintenance

* setting next snapshot version [skip ci] ([6a0d2fc](https://github.com/knowledgepixels/nanopub-query/commit/6a0d2fcdad33560bd8e5c697890e7b28b8ff46a4))
* **spaces:** remove dead npa:Invalidation extraction now that no reader consumes it ([528ac47](https://github.com/knowledgepixels/nanopub-query/commit/528ac47952cb78c261205243209457e3c51f0809))

## [1.13.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.12.0...nanopub-query-1.13.0) (2026-05-19)

### Features

* **JellyNanopubLoader:** engage circuit breaker on initial load too ([a3ff197](https://github.com/knowledgepixels/nanopub-query/commit/a3ff197404d4393794fddf5353cb27269124c612))

### Bug Fixes

* **JellyNanopubLoader:** bump lastCommittedCounter before persisting it ([57a81d7](https://github.com/knowledgepixels/nanopub-query/commit/57a81d7ea68c436bf80f7621e1c67fa36241fa0e))
* keep rdf4j alive on cold start under 5.3.1-tomcat image ([ee5fb66](https://github.com/knowledgepixels/nanopub-query/commit/ee5fb66ecccf755eb4855781098f04f7891f3381))
* **NanopubLoader:** cancel orphan tasks when executeLoading throws ([bc47979](https://github.com/knowledgepixels/nanopub-query/commit/bc4797946ca682599f134c8cc420f7891c5c59a9))
* **NanopubLoader:** record audit note when signature validation fails silently ([8bd05b3](https://github.com/knowledgepixels/nanopub-query/commit/8bd05b33694706cf5af1d7ae0bbf4a242684df6f))
* stop healthcheck from clobbering restart timestamp file ([2428aa9](https://github.com/knowledgepixels/nanopub-query/commit/2428aa94a857fedec44ac9e0218d1004b0420625))

### General maintenance

* setting next snapshot version [skip ci] ([da634cf](https://github.com/knowledgepixels/nanopub-query/commit/da634cf15e0f621d1bb23d53f4c5378a9e1e717c))

## [1.12.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.11.0...nanopub-query-1.12.0) (2026-05-18)

### Features

* expose Nanopub-Query-Loaded-Nanopub-Count response header ([486446f](https://github.com/knowledgepixels/nanopub-query/commit/486446f1e72b6b1cb9e33f091e35eaccdcd4838f))

### General maintenance

* setting next snapshot version [skip ci] ([dca7b08](https://github.com/knowledgepixels/nanopub-query/commit/dca7b084973f1b7b5b32e22f7fe7bc8d4eab0dd9))

## [1.11.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.10.0...nanopub-query-1.11.0) (2026-05-18)

### Features

* add /spaces listing route with HTML and JSON output ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([7741004](https://github.com/knowledgepixels/nanopub-query/commit/77410042a58a6f851b0d6e625475ee1cee14d97f))
* add v2 spaces vocabulary and extractor ([7f787ec](https://github.com/knowledgepixels/nanopub-query/commit/7f787ecceebf46ad57bbc7256bb2cf14cfbfa557))
* AuthorityResolver skeleton — mirror step, pointer, orphan cleanup ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([6006f33](https://github.com/knowledgepixels/nanopub-query/commit/6006f33a48ac37717d1d39cb34386a764ee21fb1))
* emit URL-prefix sub-space fallback edges in materialiser ([#93](https://github.com/knowledgepixels/nanopub-query/issues/93)) ([a72ee4d](https://github.com/knowledgepixels/nanopub-query/commit/a72ee4dcc3795eba11bc3a7c81e8a12847e6c591))
* expose Nanopub-Query-Version response header ([7de527b](https://github.com/knowledgepixels/nanopub-query/commit/7de527b772af51f449bfcd40db6bd49d8f1e96bb))
* expose spaces build/cycle metrics as Prometheus gauges ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([115c0bb](https://github.com/knowledgepixels/nanopub-query/commit/115c0bbc68fa551b0c9816097ade30a07d936ed1))
* extract gen:isMaintainedBy declarations ([#97](https://github.com/knowledgepixels/nanopub-query/issues/97)) ([b51d8f3](https://github.com/knowledgepixels/nanopub-query/commit/b51d8f39a44819317854d56dfed96d3a4ae89937))
* extract gen:isSubSpaceOf declarations and id-prefix triples ([#93](https://github.com/knowledgepixels/nanopub-query/issues/93)) ([483579e](https://github.com/knowledgepixels/nanopub-query/commit/483579eba3c3836074c4c1ea7d7aeef55c8cc24a))
* incremental delta cycles + invalidation propagation + periodic rebuild ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([65ff538](https://github.com/knowledgepixels/nanopub-query/commit/65ff5386113695b365055713e84bc7aac19e212f))
* materialize canonical foaf:name per agent into trust + spaces graphs ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([bf9d14c](https://github.com/knowledgepixels/nanopub-query/commit/bf9d14c84465ed682498f7a6ab4974d9b5d65eca)), closes [nanopub-registry#113](https://github.com/knowledgepixels/nanopub-registry/issues/113) [post-#113](https://github.com/knowledgepixels/post-/issues/113) [#89](https://github.com/knowledgepixels/nanopub-query/issues/89)
* per-tier SPARQL UPDATE loops in the full-build path ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([c04bdaa](https://github.com/knowledgepixels/nanopub-query/commit/c04bdaa008d4b607d7a2bac5a59c0b976ddcd271))
* recognize 4 more 3PFF participation predicates as role instances ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([b27678a](https://github.com/knowledgepixels/nanopub-query/commit/b27678a9a879c6bf6d9428e910eca0aa9aafd936))
* validate downward observer-tier grants from admin/maintainer/member ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([5d1f617](https://github.com/knowledgepixels/nanopub-query/commit/5d1f617d6c08919d85a3cc3f83ea2115211eb95a))
* validate maintained-resource declarations in materialiser admit pass ([#97](https://github.com/knowledgepixels/nanopub-query/issues/97)) ([b82219c](https://github.com/knowledgepixels/nanopub-query/commit/b82219c1cae60cf8db9e8ff69e196d43ea96749d))
* validate sub-space declarations in materialiser admit pass ([#93](https://github.com/knowledgepixels/nanopub-query/issues/93)) ([0e029ed](https://github.com/knowledgepixels/nanopub-query/commit/0e029ed57cc4312160804ed6c5431b48fb2068f0))
* wire SpacesExtractor into NanopubLoader + invalidation hook ([1cd4c98](https://github.com/knowledgepixels/nanopub-query/commit/1cd4c98646030c8efbe37b9fb572e0c65b47fcf9))

### Dependency updates

* **deps:** bump exec-maven-plugin from 3.5.0 to 3.6.3 ([a5567a1](https://github.com/knowledgepixels/nanopub-query/commit/a5567a15fefcf0f0ec8c1854e6cc84f0d48afa3d))
* **deps:** bump maven-compiler-plugin from 3.14.0 to 3.15.0 ([f7a5a2a](https://github.com/knowledgepixels/nanopub-query/commit/f7a5a2a23f9bf19edfac15410d0beb50575c770c))
* **deps:** bump maven-shade-plugin from 3.6.0 to 3.6.2 ([f89f9b1](https://github.com/knowledgepixels/nanopub-query/commit/f89f9b161ab7cdad07e3551552a0c6121f8359ac))
* **deps:** bump maven-source-plugin from 3.3.1 to 3.4.0 ([f0702cc](https://github.com/knowledgepixels/nanopub-query/commit/f0702ccdb4a0d5fbbdba67bc990679d392419662))
* **deps:** bump maven-surefire-plugin from 3.5.3 to 3.5.5 ([ce7d275](https://github.com/knowledgepixels/nanopub-query/commit/ce7d2759deb5cfb955e854cfac1bad8f332181d0))
* **deps:** bump mockito-core from 5.21.0 to 5.23.0 ([39e246f](https://github.com/knowledgepixels/nanopub-query/commit/39e246f21dcc78f7f6aaf1def9f54f173e2ea2ea))
* **deps:** bump nanopub from 1.86.1 to 1.86.2 ([23129e4](https://github.com/knowledgepixels/nanopub-query/commit/23129e4f4168a5302019f140953567dc8ee3cad3))
* **deps:** bump nanopub from 1.86.2 to 1.87.1 ([8ff58b7](https://github.com/knowledgepixels/nanopub-query/commit/8ff58b778aa02779f9869300380be848c0b920d0))
* **deps:** bump rdf4j from 5.1.2 to 5.3.0 ([da46085](https://github.com/knowledgepixels/nanopub-query/commit/da46085665c456da21237cede05da0f5d703d4b3))
* **deps:** bump rdf4j-repository-http and rdf4j-sail-nativerdf from 5.3.0 to 5.3.1 ([e541b11](https://github.com/knowledgepixels/nanopub-query/commit/e541b114a4b37e949a039227a6dcb11c5aa309fb))

### Bug Fixes

* allow setResetting() from LOADING_INITIAL and RESETTING ([6679725](https://github.com/knowledgepixels/nanopub-query/commit/66797259ae9d50f43faecba202760dca3fba668a))
* also gate maintained-resource extraction on gen:MaintainedResource type marker ([#97](https://github.com/knowledgepixels/nanopub-query/issues/97)) ([8fde48e](https://github.com/knowledgepixels/nanopub-query/commit/8fde48ee0a8baf915009b226f0959023224a7249))
* bypass RDF4J transaction wrapping for tier-loop UPDATEs ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([888738e](https://github.com/knowledgepixels/nanopub-query/commit/888738e5a78f1d8325e9887a1756caf6882dbbc9))
* drop observer authority sub-tiers per policy table ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([e77dd02](https://github.com/knowledgepixels/nanopub-query/commit/e77dd0253ac4513626550e6ff63524434e2b942b))
* flip backcompat role-predicate direction to match publisher convention ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([7bd62d2](https://github.com/knowledgepixels/nanopub-query/commit/7bd62d2e965478c7803b04176a3ffb38aa8dfcc9))
* hoist invalidation FILTER + anchor non-admin tiers on attachments ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([d981458](https://github.com/knowledgepixels/nanopub-query/commit/d981458d41adf333ebc48e7e62dcedb0a4f68d73))
* read npa:hasLoadNumber from admin graph, not spacesGraph ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([918ab18](https://github.com/knowledgepixels/nanopub-query/commit/918ab1868666899a1d0317648f08caad347e90a3))
* reorder admin + non-admin tier templates for RDF4J query planner ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([5eac546](https://github.com/knowledgepixels/nanopub-query/commit/5eac546beadb3269664654e3bfd259449a492e28))
* SPARQL parse error in tier-loop invalidation filter ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([d363d40](https://github.com/knowledgepixels/nanopub-query/commit/d363d40760a1994164b9ff3491993e03afb0aae8))
* split observer + member tiers by publisher-kind to dodge timeouts ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([131c710](https://github.com/knowledgepixels/nanopub-query/commit/131c7103a04679ac1520802e875782d012fd3c47))

### Documentation

* add worked agent-listing query + three-way status semantics ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([5e4e244](https://github.com/knowledgepixels/nanopub-query/commit/5e4e244193555efa58fc6547e57d0cd5f5cc31b4))
* base URL-prefix fallback suppression on validated rows, not raw declarations ([#93](https://github.com/knowledgepixels/nanopub-query/issues/93)) ([fa2707a](https://github.com/knowledgepixels/nanopub-query/commit/fa2707aec03437fd351030f17bae1b0f925fbdb1))
* drop for-space redirect, document in-query pointer pattern ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([6094e5e](https://github.com/knowledgepixels/nanopub-query/commit/6094e5e07e11d0f8f235e00289f69a5f5d2704c4))
* drop redundant SubSpaceLink type, copy validated declarations as-is ([#93](https://github.com/knowledgepixels/nanopub-query/issues/93)) ([226dbdb](https://github.com/knowledgepixels/nanopub-query/commit/226dbdb0f5bf46e8067e445f19d28ab6533357a9))
* drop SERVICE clause from worked-example query, names are now mirrored ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([1e84430](https://github.com/knowledgepixels/nanopub-query/commit/1e84430c29b0e869d695c452ed1508e6487949cd)), closes [#90](https://github.com/knowledgepixels/nanopub-query/issues/90)
* **plan:** add dct:created stamps and explicit tier INSERT sketch ([ae83cdd](https://github.com/knowledgepixels/nanopub-query/commit/ae83cdd9849a1c70645332ecb2b65d318f0b8052))
* **plan:** add gen:RoleAssignment entry for root admins in self-rooted gen:Space nanopubs ([8dc26c1](https://github.com/knowledgepixels/nanopub-query/commit/8dc26c17c08eaef91aad549ec2bb8443269a52de))
* **plan:** add gen:SpaceMemberRole to type list and gen:RoleAssignment extraction shape ([cf88f03](https://github.com/knowledgepixels/nanopub-query/commit/cf88f03cc489bb710ad8b0a75ae2a40bf8aa29a5))
* **plan:** add signer info to npa:SpaceRef entries ([c614509](https://github.com/knowledgepixels/nanopub-query/commit/c6145098341faca887a845f5b6ad8b196aee4f93))
* **plan:** add v2 alternative for space repositories ([b0b2015](https://github.com/knowledgepixels/nanopub-query/commit/b0b201599edd3defa2532dda99a50d79f403d90f))
* **plan:** clarify pending-cycle flag name, <ts> shorthand, and tier order ([9738a72](https://github.com/knowledgepixels/nanopub-query/commit/9738a722d14b3ee33760dac81ea40f750d9556f2))
* **plan:** clarify role-type hardcoding in space-repositories plan ([fd97278](https://github.com/knowledgepixels/nanopub-query/commit/fd9727892ae9a4806bb75f40bf5baa174af6ddc8))
* **plan:** copy role tier rdf:type triple in gen:SpaceMemberRole extraction ([8b04004](https://github.com/knowledgepixels/nanopub-query/commit/8b0400499a3901e43680fa8068d992f02df741a9))
* **plan:** drop gen:ViewDisplay and gen:ResourceView from v2 plan ([302bd3c](https://github.com/knowledgepixels/nanopub-query/commit/302bd3cef0354582deabfc5e1eb1f69c1ae91fea))
* **plan:** drop profile fields, pin earliest-root transition default, note role reuse ([3e1653b](https://github.com/knowledgepixels/nanopub-query/commit/3e1653b37b0fd24f2df5b2a55eda3d26e550ce69))
* **plan:** drop v2 suffix; the v2 plan is now the plan ([90a197e](https://github.com/knowledgepixels/nanopub-query/commit/90a197e14f6d14468a8481cbbe2bbd6c05ebaf52))
* **plan:** drop working-title qualifiers; names canonical ([05a2bef](https://github.com/knowledgepixels/nanopub-query/commit/05a2bef0221ee7485edcf79e887ea77946594b85))
* **plan:** hook invalidation extraction into existing loader type-propagation loop ([721e338](https://github.com/knowledgepixels/nanopub-query/commit/721e338bcde40867b6bde09a75fef75418c4d3e3))
* **plan:** incremental, load-number-driven space state graph ([83817c7](https://github.com/knowledgepixels/nanopub-query/commit/83817c7a2e24b3a51972f78d23632a2f78cc166b))
* **plan:** introduce npa:RoleDeclaration class for gen:SpaceMemberRole extractions ([eabfcfa](https://github.com/knowledgepixels/nanopub-query/commit/eabfcfa836447a56fb2e55c93f23e1766112c9e5))
* **plan:** invalidation filter on spacesGraph reads, plus operational details ([d87aadc](https://github.com/knowledgepixels/nanopub-query/commit/d87aadc936f71d7db03427d2b8aca2fbd79659a0))
* **plan:** late-arrival handling, per-definition cleanup, parallel rebuilds with periodic flag ([c921e9d](https://github.com/knowledgepixels/nanopub-query/commit/c921e9d80af6a27f385ca8b4e915c625c69704a2))
* **plan:** list predefined types for spaces repo, inline shared sections ([5dcd852](https://github.com/knowledgepixels/nanopub-query/commit/5dcd8529e239b7fc69821a301030de20744fdd5e))
* **plan:** lowercase 'graph' keyword in Turtle snippets ([11b66cb](https://github.com/knowledgepixels/nanopub-query/commit/11b66cb9d35f61d94d82ee290c211367bca1e6c3))
* **plan:** pin npa:processedUpTo storage and npa:rootNanopub semantics ([2b450f8](https://github.com/knowledgepixels/nanopub-query/commit/2b450f85e2f1631cd30141e9bcfc5f49f5a1e77b))
* **plan:** refresh Key files and Verification to match current design ([e28cf15](https://github.com/knowledgepixels/nanopub-query/commit/e28cf1573698951944da70a94c6c7490726f747d))
* **plan:** rename to gen:RoleInstantiation, add gen:hasRole extraction, widen admin instantiation ([44b2e05](https://github.com/knowledgepixels/nanopub-query/commit/44b2e059803f7fdeeafd4c2e2fb51e0143185c93))
* **plan:** revert to upper-case SPARQL keywords in Turtle snippets ([3a00ff0](https://github.com/knowledgepixels/nanopub-query/commit/3a00ff0b662b164264fb39cee0d8f38534228c10))
* **plan:** rootless gen:Space nanopubs act as their own root ([be18666](https://github.com/knowledgepixels/nanopub-query/commit/be1866628aaadf9dbddfab3c856f2ec591117526))
* **plan:** specify triples added per gen:Space and gen:SpaceMemberRole nanopub ([0a257d3](https://github.com/knowledgepixels/nanopub-query/commit/0a257d35206e33010ac5ee653906a8e9f2c03b50))
* **plan:** use dedicated npa: subject IRIs per extraction entry ([d7b92ec](https://github.com/knowledgepixels/nanopub-query/commit/d7b92ec0be367be6fc058f76b0efffc79f22b72c))
* **plan:** validation rule, role-declaration gate note, backcompat via registry typing ([b17a004](https://github.com/knowledgepixels/nanopub-query/commit/b17a004722e429a29be66e306e6bcd765dca929d))
* rename plan-space-repositories.md to design-space-repositories.md ([59e9929](https://github.com/knowledgepixels/nanopub-query/commit/59e99291f62da66cfbc858e4b64b9f94a949f0e4)), closes [74-#87](https://github.com/knowledgepixels/74-/issues/87) [#87](https://github.com/knowledgepixels/nanopub-query/issues/87)

### Tests

* add unit tests for SpacesExtractor ([b85168c](https://github.com/knowledgepixels/nanopub-query/commit/b85168ca0c0ff6e7f07c846085309f4713a6321d))

### General maintenance

* setting next snapshot version [skip ci] ([7dfb989](https://github.com/knowledgepixels/nanopub-query/commit/7dfb989a48666ebac3487b9b716120f5ec362e84))

### Refactoring

* emit only the immediate URL-path parent (direct-parent semantics) ([#93](https://github.com/knowledgepixels/nanopub-query/issues/93)) ([32b2678](https://github.com/knowledgepixels/nanopub-query/commit/32b2678ac8801507ecb227c98dd7e3785ce94426))
* remove v1 spaces infrastructure ([0326680](https://github.com/knowledgepixels/nanopub-query/commit/0326680cae9eb3195616c997675f9bb580c97ff9))
* report distinct-subject totals in space-state build/cycle logs ([#62](https://github.com/knowledgepixels/nanopub-query/issues/62)) ([f77712e](https://github.com/knowledgepixels/nanopub-query/commit/f77712e79796c1ba867682955c9b4ad15b7c1bf6))

## [1.10.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.9.0...nanopub-query-1.10.0) (2026-04-22)

### Features

* add loader liveness diagnostics and URI-tagged warn/retry logs ([0286085](https://github.com/knowledgepixels/nanopub-query/commit/02860851fd0eacbbbda7d1b973f0a6956af50f27))

### Bug Fixes

* harden TripleStore HTTP-client lifecycle ([fbe4205](https://github.com/knowledgepixels/nanopub-query/commit/fbe42054281363c0a9144cf44bcc14e400cacc29))

### Performance improvements

* skip redundant admin-repo writes on idle loadUpdates polls ([f9cfd9a](https://github.com/knowledgepixels/nanopub-query/commit/f9cfd9aa573b332b3763b1ee70a35433c2d1cec1))

### General maintenance

* setting next snapshot version [skip ci] ([2975ce4](https://github.com/knowledgepixels/nanopub-query/commit/2975ce4c34beaa594ba6085bc90c6a735362cf2d))

## [1.9.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.8.0...nanopub-query-1.9.0) (2026-04-20)

### Features

* add env-var flags to disable trust-state and spaces features ([c504a9a](https://github.com/knowledgepixels/nanopub-query/commit/c504a9a34c2f6571bc0f02a50d87b08c63160070))
* add SpaceRegistry skeleton (in-memory, no consumer yet) ([9bf1a4d](https://github.com/knowledgepixels/nanopub-query/commit/9bf1a4d1c8dd1056749495002225a48067f9569b))
* add TrustStateRegistry skeleton (in-memory, no consumer yet) ([2b49776](https://github.com/knowledgepixels/nanopub-query/commit/2b4977631d3cd0602884a030a2596190de52b422))
* bootstrap trust state registry from persisted pointer ([0926256](https://github.com/knowledgepixels/nanopub-query/commit/0926256543ba0d5d5e33938ad0c741940426fe45))
* conservative circuit breaker in JellyNanopubLoader ([253fab8](https://github.com/knowledgepixels/nanopub-query/commit/253fab8f2b0507d245dfe78c76a3b9c4f01b03a5)), closes [#73](https://github.com/knowledgepixels/nanopub-query/issues/73)
* detect space-defining nanopubs in NanopubLoader ([a4c3d75](https://github.com/knowledgepixels/nanopub-query/commit/a4c3d7522db9d5503f23739298215510c230a760))
* detect trust state hash changes via existing update poll ([438af45](https://github.com/knowledgepixels/nanopub-query/commit/438af45968d8dcb4730e040b787d1b35b41afbfc))
* expand SpaceRegistry with role properties, source index, and persistence ([fdbfc9b](https://github.com/knowledgepixels/nanopub-query/commit/fdbfc9b40e68051569cae94fc83e88ec639d1b7d))
* fetch and parse trust state snapshots ([19011b8](https://github.com/knowledgepixels/nanopub-query/commit/19011b8edb4eb28566677dd8fd7bfdf43284b014))
* load space-defining nanopubs into space_<spaceRef> repos ([60800db](https://github.com/knowledgepixels/nanopub-query/commit/60800db998a0534938dadc14a4f0d5fe89b97eb9))
* materialize trust state snapshots into the trust repo ([e92c62c](https://github.com/knowledgepixels/nanopub-query/commit/e92c62cef4fe7c5e4e535b08c156f42c51599fd0))
* optional per-instance disable of full/text/last30d repo writes ([44b16aa](https://github.com/knowledgepixels/nanopub-query/commit/44b16aacd42edaa2fde7f0702cb63da6be436bf5))
* prune old trust states beyond retention window ([28f41bd](https://github.com/knowledgepixels/nanopub-query/commit/28f41bd5d67b5817197166355332faa30b99d6d9))
* scan type_<gen:Space> repo at startup to back-fill SpaceRegistry ([37f6986](https://github.com/knowledgepixels/nanopub-query/commit/37f69868d508ef5caa62b5c2edb294d3ff1025c6))
* skip checksum and count tracking for space_ repos ([4e9ede0](https://github.com/knowledgepixels/nanopub-query/commit/4e9ede031cabd14a987cc9460d909f4a0395672f))

### Bug Fixes

* bound HTTP timeouts on the shared TripleStore client ([98e8e36](https://github.com/knowledgepixels/nanopub-query/commit/98e8e36ff5d2bdc1d7619d712c75a11bcfaa583e))
* clean up misleading and low-severity logging in NanopubLoader ([3fa5527](https://github.com/knowledgepixels/nanopub-query/commit/3fa5527acdb16a2b683c771bf8d1b6addb0360b8))
* skip eviction for actively-used repos in TripleStore ([ab70cd2](https://github.com/knowledgepixels/nanopub-query/commit/ab70cd243831f76eddf054c450bbcbe34ee5ff29))
* skip misleading initial nanopub-count/checksum triples for non-tracking repos ([88ac66b](https://github.com/knowledgepixels/nanopub-query/commit/88ac66bd6bcb551f5db4320b90e18f876196ce7d))
* skip nanopub-count/checksum init for the admin repo too ([14bef1d](https://github.com/knowledgepixels/nanopub-query/commit/14bef1da71c77ee34a6e61f44d2e3f06f57c2c49))
* synchronise SpaceRegistry state access across threads ([f219ad5](https://github.com/knowledgepixels/nanopub-query/commit/f219ad51f878800318e028f4936e633c8c78150f)), closes [#62](https://github.com/knowledgepixels/nanopub-query/issues/62) [#71](https://github.com/knowledgepixels/nanopub-query/issues/71)
* tolerate null pathCount/ratio/quota on skipped accounts ([6f391f5](https://github.com/knowledgepixels/nanopub-query/commit/6f391f50f99769ea67b59f76882a2e1f00dd9f72))

### Performance improvements

* exponential backoff with jitter in NanopubLoader retry loops ([32533ee](https://github.com/knowledgepixels/nanopub-query/commit/32533eedaabfaf7cfc19e696f0f6b0bb3b4f8e7d)), closes [#71](https://github.com/knowledgepixels/nanopub-query/issues/71)
* make StatusController.getRegistrySetupId() lock-free ([de14135](https://github.com/knowledgepixels/nanopub-query/commit/de141356dff80e2e67b7cbef39a228bc115ab021))
* move MetricsCollector.updateMetrics() off the event loop ([9e17243](https://github.com/knowledgepixels/nanopub-query/commit/9e172431396e5dff2dee6d26d932f82299cc22a9))
* raise HTTP pool sizes and consolidate on a shared client ([dbba486](https://github.com/knowledgepixels/nanopub-query/commit/dbba4866982443ace04d6168b2de1c0ac43a03e4))

### General maintenance

* setting next snapshot version [skip ci] ([e02316b](https://github.com/knowledgepixels/nanopub-query/commit/e02316bf9612d036963cb7f72a23748a47de1244))

### Refactoring

* align space-repo foundation with thin single-repo model ([cb0b42c](https://github.com/knowledgepixels/nanopub-query/commit/cb0b42ce730e8e0e66e75c94c8b31bf89ce4f96a))

## [1.8.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.7.0...nanopub-query-1.8.0) (2026-04-08)

### Features

* forward registry coverage agents header ([b89d5c6](https://github.com/knowledgepixels/nanopub-query/commit/b89d5c6ae37b6bbf9845d7b2263a7b6638996787))

### Bug Fixes

* revert to Load-Counter header and afterCounter param ([9d44660](https://github.com/knowledgepixels/nanopub-query/commit/9d44660ade0001533cb77700aea1a403686732c4))

### General maintenance

* setting next snapshot version [skip ci] ([b0fd218](https://github.com/knowledgepixels/nanopub-query/commit/b0fd218cba695f1e1d15f4cf74b66347ae150ace))

## [1.7.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.6.0...nanopub-query-1.7.0) (2026-04-08)

### Features

* align with registry seqNum API and forward registry metadata headers ([655245f](https://github.com/knowledgepixels/nanopub-query/commit/655245fe5a2c101c5516e3280e94dae83fff9eba))

### Bug Fixes

* prevent event loop blocking from network I/O and lock contention ([3209b71](https://github.com/knowledgepixels/nanopub-query/commit/3209b71f0a6a5812286adc645c6d2260a1efe1fb))

### General maintenance

* setting next snapshot version [skip ci] ([d51d30f](https://github.com/knowledgepixels/nanopub-query/commit/d51d30fe3eb0610e224dba5aa9bb8e8d1b45d9af))

## [1.6.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.5.0...nanopub-query-1.6.0) (2026-03-27)

### Features

* add informational HTTP headers and HEAD request support ([04fe4bb](https://github.com/knowledgepixels/nanopub-query/commit/04fe4bb5ae53addef093c7163ee701d2eed3202d))

### Bug Fixes

* detect registry reset on upgrade and add FORCE_RESYNC env var ([6a317cd](https://github.com/knowledgepixels/nanopub-query/commit/6a317cdb196181679751a2520074b37ffb6a41d6))

### General maintenance

* copy only the fat JAR in local.Dockerfile ([60f4836](https://github.com/knowledgepixels/nanopub-query/commit/60f4836c490a3a07bd1c4cfbef64177faeb490e3))
* setting next snapshot version [skip ci] ([8d95118](https://github.com/knowledgepixels/nanopub-query/commit/8d95118987e3db996d0b02ee1ef22cfdbb08916e))

## [1.5.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.4.1...nanopub-query-1.5.0) (2026-03-27)

### Features

* allow previewing unpublished nanopub queries via URL parameter ([#60](https://github.com/knowledgepixels/nanopub-query/issues/60)) ([9231d69](https://github.com/knowledgepixels/nanopub-query/commit/9231d6900056b631b1e27c37bb21530205bc2bb8))
* detect and recover from Nanopub Registry resets ([1927e98](https://github.com/knowledgepixels/nanopub-query/commit/1927e98477d03e0298117033a3b1b3e635e89d00))

### Dependency updates

* **core-deps:** update org.nanopub:nanopub dependency to v1.86.1 ([7649559](https://github.com/knowledgepixels/nanopub-query/commit/76495599d73bfbf939367a4519975b9e404a66f6))
* **deps:** update package-lock.json for improved compatibility and security ([55bf37c](https://github.com/knowledgepixels/nanopub-query/commit/55bf37c43b832b8bcf16baae1c9d06d53ab03748))

### Documentation

* add implementation plan for space repositories ([85e5a53](https://github.com/knowledgepixels/nanopub-query/commit/85e5a53d2023e5d8f9a2c966b1004843846b6127))

### Tests

* **deps:** add org.nanopub:nanopub-testsuite-connector dependency v1.0.0 ([58e31f5](https://github.com/knowledgepixels/nanopub-query/commit/58e31f53e6903e1346adb31ca864e935d6b0c19c))

### Build and continuous integration

* **release:** automate main branch update after release ([d9fa804](https://github.com/knowledgepixels/nanopub-query/commit/d9fa80409ea9cc02824308ae90114ceb1f729ef7))

### General maintenance

* remove testsuite submodule ([11f6cd9](https://github.com/knowledgepixels/nanopub-query/commit/11f6cd93cd8135bc0746d672cbb30db3e7409f33))
* remove unused git submodule execution from exec-maven-plugin ([f5c86b1](https://github.com/knowledgepixels/nanopub-query/commit/f5c86b1683b4ef7d02d64e2aa100a6880ca3e745))
* setting next snapshot version [skip ci] ([9c6427a](https://github.com/knowledgepixels/nanopub-query/commit/9c6427a8a7119b223342c40df60e4d5986a04496))
* **vocabulary:** add KPXL_GRLC class for GRLC vocabulary IRIs and update references in GrlcSpec ([4394464](https://github.com/knowledgepixels/nanopub-query/commit/439446407edb6b2defa186d68d1f88327b7ac4eb))

### Refactoring

* **tests:** replace file path loading with TestSuiteEntry for nanopub tests ([45caa04](https://github.com/knowledgepixels/nanopub-query/commit/45caa049761c5a9a06adc30ad833519b511dd31a))

## [1.4.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.4.0...nanopub-query-1.4.1) (2026-03-10)

### Bug Fixes

* **NanopubLoader:** add max retry limit to prevent loading from hanging indefinitely ([fed751a](https://github.com/knowledgepixels/nanopub-query/commit/fed751a0d5d0f6b42d6f37080548acc3552f816b)), closes [#57](https://github.com/knowledgepixels/nanopub-query/issues/57)
* resolve api-version=latest locally instead of via network calls ([ecc13bb](https://github.com/knowledgepixels/nanopub-query/commit/ecc13bbfefccf28c6b1b6e9720e19a5dce8781e8)), closes [#58](https://github.com/knowledgepixels/nanopub-query/issues/58)

### General maintenance

* setting next snapshot version [skip ci] ([bdf0679](https://github.com/knowledgepixels/nanopub-query/commit/bdf0679f43f17a002008929145d9d3294d7bad43))

### Refactoring

* **GrlcSpec:** rename logger variable for consistency and improve logging messages ([c5531c0](https://github.com/knowledgepixels/nanopub-query/commit/c5531c09a0c1356da862c65b2beec97c6ba0edcc))

## [1.4.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.3.0...nanopub-query-1.4.0) (2026-02-24)

### Features

* Adjust Accept header Media types for Construct queries ([2babdf7](https://github.com/knowledgepixels/nanopub-query/commit/2babdf7b5fffa7f6a5ba51f7448bb6d98527d306))

### General maintenance

* setting next snapshot version [skip ci] ([a65280d](https://github.com/knowledgepixels/nanopub-query/commit/a65280d410dae5638e550766b9285641a4cf9030))

## [1.3.0](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.2.4...nanopub-query-1.3.0) (2026-02-05)

### Features

* File extensions (e.g. '.csv') as alternative to HTTP headers ([66e9f92](https://github.com/knowledgepixels/nanopub-query/commit/66e9f9265b3e86db517ffa52df08f58c65dbf424))
* Support 'application/xml' in OpenApi spec page ([0115956](https://github.com/knowledgepixels/nanopub-query/commit/01159566ecf435badd625f1f3b6f48250baa255e))

### Bug Fixes

* Fix OpenApiSpecPageTest ([a1dbc1d](https://github.com/knowledgepixels/nanopub-query/commit/a1dbc1d7b27460540128035a538b9ca2b30bf212))
* **StatusController:** Report original exception when rollback fails ([5e42c91](https://github.com/knowledgepixels/nanopub-query/commit/5e42c9111518520f715e11bc434f3b29f8c5bfe6))

### General maintenance

* add contributing guidelines ([7267870](https://github.com/knowledgepixels/nanopub-query/commit/7267870ca9d30b57ce6675f09c81841b113d1445))
* setting next snapshot version [skip ci] ([8052bb5](https://github.com/knowledgepixels/nanopub-query/commit/8052bb5fd4cd9b86ef25edecd07f3ef99bf98102))

## [1.2.4](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.2.3...nanopub-query-1.2.4) (2026-01-08)

### Bug Fixes

* Reactivate healthtest and make it work again ([8abbf41](https://github.com/knowledgepixels/nanopub-query/commit/8abbf41314d7ab4d209681717955608078d13dab))
* Revert and switch to other rdf4j image, to solve curl problem ([0a10d04](https://github.com/knowledgepixels/nanopub-query/commit/0a10d04afc6a99233d7353b1416d762e50dc88d7))

### General maintenance

* setting next snapshot version [skip ci] ([2c1dd9f](https://github.com/knowledgepixels/nanopub-query/commit/2c1dd9fd449615e4d11f62f11d8ad88cce6a2a6a))

## [1.2.3](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.2.2...nanopub-query-1.2.3) (2026-01-07)

### Bug Fixes

* **NanopubLoader:** Defer meta loading to fix half-loaded nanopubs ([1e8fca1](https://github.com/knowledgepixels/nanopub-query/commit/1e8fca121a119709f4d7ba84bb9459e10759cdfd))

### General maintenance

* Add nohub.out to .gitignore ([ad0bed4](https://github.com/knowledgepixels/nanopub-query/commit/ad0bed45f2a1db34f000e49679f6a14c19a75341))
* setting next snapshot version [skip ci] ([3b8013f](https://github.com/knowledgepixels/nanopub-query/commit/3b8013ffe32f8987da51126f16ca0f1179721fb1))

## [1.2.2](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.2.1...nanopub-query-1.2.2) (2026-01-07)

### Dependency updates

* **core-deps:** update eclipse:temurin base image to v25-jre ([2ec3436](https://github.com/knowledgepixels/nanopub-query/commit/2ec34366408f370e0e1041f1dc6f636fc82262bc))
* **deps:** update org.jacoco:jacoco-maven-plugin version to v0.8.14 ([1b4db46](https://github.com/knowledgepixels/nanopub-query/commit/1b4db46016863a02239f74d2b6e37b3a09ff2640))

### Bug Fixes

* **init-dirs.sh:** File permissions caused problems in particular setting ([72e3452](https://github.com/knowledgepixels/nanopub-query/commit/72e34524fc1f86485f12d39f5783221f442352bb))
* Logging works again ([c47e142](https://github.com/knowledgepixels/nanopub-query/commit/c47e1423cd2963e8d1babd7cafce504159fbf2ef))

### Performance improvements

* lucene indexing, reduce idle CPU usage ([8e7abba](https://github.com/knowledgepixels/nanopub-query/commit/8e7abba4ee61557556505661323064bebde23cab)), closes [#53](https://github.com/knowledgepixels/nanopub-query/issues/53)

### Tests

* **deps:** update org.mockito:mockito-core dependency to v5.21.0 ([0471c28](https://github.com/knowledgepixels/nanopub-query/commit/0471c2817484fd68f841644c9072b62654225e20))

### Build and continuous integration

* **deps:** update com.google.cloud.tools:jib-maven-plugin dependency to v3.5.1 ([1639a82](https://github.com/knowledgepixels/nanopub-query/commit/1639a822c95c426069155653688b6ba594266d64))
* **deps:** update org.apache.maven.plugins:maven-javadoc-plugin dependency to v3.12.0 ([849fd26](https://github.com/knowledgepixels/nanopub-query/commit/849fd26d8e0a357d46aece2816e2a036df5b70d8))

### General maintenance

* Add .vscode to .gitignore ([5dc5863](https://github.com/knowledgepixels/nanopub-query/commit/5dc58637448fcf03af024a3524f802ac81d0657d))
* code clean up ([94fceb3](https://github.com/knowledgepixels/nanopub-query/commit/94fceb3c7002361cb4ee466f1908cfb13a11008b))
* **docker:** clean and update related resources ([a67784d](https://github.com/knowledgepixels/nanopub-query/commit/a67784ded8187c926b2f5706032f00d7fecda348))
* setting next snapshot version [skip ci] ([e45f2b4](https://github.com/knowledgepixels/nanopub-query/commit/e45f2b4f2699675ee7f505f5559f5d7ed704bf64))

## [1.2.1](https://github.com/knowledgepixels/nanopub-query/compare/nanopub-query-1.2.0...nanopub-query-1.2.1) (2025-12-19)

### Dependency updates

* **core-deps:** update org.apache.commons:commons-exec dependency to v1.6.0 ([810c6dd](https://github.com/knowledgepixels/nanopub-query/commit/810c6ddf6e33e9abbf3f1cae7d2b34d8c240e651))

### Bug Fixes

* Use 'cp' instead of 'mv' ([f8eebfa](https://github.com/knowledgepixels/nanopub-query/commit/f8eebfac6fe358dfdbea342e5c1ce70f0cae99aa))

### Build and continuous integration

* **pom:** update configuration by using JIB for building the image ([660c5de](https://github.com/knowledgepixels/nanopub-query/commit/660c5def0660c292b99816fa207e616bbfcf5338))
* **release:** remove Maven configuration ([c355a05](https://github.com/knowledgepixels/nanopub-query/commit/c355a051f94bb187107bda50cc2c5c7855f00017))

### General maintenance

* **pom:** use variable for main class in run configuration ([3027447](https://github.com/knowledgepixels/nanopub-query/commit/3027447ece48dfd59155b20e500123b574415898))
* **release:** update config to use a different mavenTarget ([4ceb494](https://github.com/knowledgepixels/nanopub-query/commit/4ceb494c9c13e0d3e2f3479b1fbc61fbcd1ffe9a))
