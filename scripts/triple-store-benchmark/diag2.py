X = '<https://w3id.org/np/RAylrvDsnL1RisAvEmKcC8bdbsvKdKMbqpIJgWkre0TNE>'
U3 = "{ %s ?p ?o } union { ?s %s ?o } union { ?s ?p %s }" % (X, X, X)
V = "values ?gp { np:hasAssertion np:hasProvenance np:hasPublicationInfo }"
run([
 ("a  union + { ?np npa:hasGraph ?g }",                   "select * { graph ?g { %s } graph npa:graph { ?np npa:hasGraph ?g } } limit 100" % U3),
 ("b  union + { ?np ?gp ?g } (any predicate)",            "select * { graph ?g { %s } graph npa:graph { ?np ?gp ?g } } limit 100" % U3),
 ("c  union + { ?np ?gp ?g . values ?gp } (as published)", "select * { graph ?g { %s } graph npa:graph { ?np ?gp ?g . %s } } limit 100" % (U3, V)),
 ("d  union + { values ?gp . ?np ?gp ?g }",                "select * { graph ?g { %s } graph npa:graph { %s ?np ?gp ?g } } limit 100" % (U3, V)),
 ("e  union + three fixed predicates as union",            "select * { graph ?g { %s } graph npa:graph { {?np np:hasAssertion ?g} union {?np np:hasProvenance ?g} union {?np np:hasPublicationInfo ?g} } } limit 100" % U3),
 ("f  (a) + signature and date patterns",                 "select * { graph ?g { %s } graph npa:graph { ?np npa:hasGraph ?g . ?np npa:hasValidSignatureForPublicKey ?pk . ?np dct:created ?date } } limit 100" % U3),
 ("g  (f) + filter not exists (invalidation)",            "select * { graph ?g { %s } graph npa:graph { ?np npa:hasGraph ?g . ?np npa:hasValidSignatureForPublicKey ?pk . ?np dct:created ?date . filter not exists { ?npx npx:invalidates ?np ; npa:hasValidSignatureForPublicKey ?pk } } } limit 100" % U3),
 ("h  (g) with minus instead of not exists",              "select * { graph ?g { %s } graph npa:graph { ?np npa:hasGraph ?g . ?np npa:hasValidSignatureForPublicKey ?pk . ?np dct:created ?date . minus { ?npx npx:invalidates ?np ; npa:hasValidSignatureForPublicKey ?pk } } } limit 100" % U3),
 ("i  not exists alone on 100 nanopubs",                  "select * { graph npa:graph { { select ?np ?pk { ?np npa:hasValidSignatureForPublicKey ?pk } limit 100 } filter not exists { ?npx npx:invalidates ?np ; npa:hasValidSignatureForPublicKey ?pk } } }"),
 ("j  one subject lookup + optional in other graph",      "select * { graph npa:graph { %s np:hasPublicationInfo ?pig } optional { graph ?pig { %s dct:creator ?by } } }" % (X, X)),
])
