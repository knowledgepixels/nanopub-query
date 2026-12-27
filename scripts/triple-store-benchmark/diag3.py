X = '<https://w3id.org/np/RAylrvDsnL1RisAvEmKcC8bdbsvKdKMbqpIJgWkre0TNE>'
U3 = "{ %s ?p ?o } union { ?s %s ?o } union { ?s ?p %s }" % (X, X, X)
G3 = "graph npa:graph { {?np np:hasAssertion ?g} union {?np np:hasProvenance ?g} union {?np np:hasPublicationInfo ?g} }"
SD = "graph npa:graph { ?np ?sp ?pk . filter(?sp = npa:hasValidSignatureForPublicKey) } graph npa:graph { ?np ?dp ?date . filter(?dp = dct:created) }"
SD2 = "graph npa:graph { ?np npa:hasValidSignatureForPublicKey ?pk . ?np dct:created ?date }"
NE = "filter not exists { graph npa:graph { ?npx npx:invalidates ?np ; npa:hasValidSignatureForPublicKey ?pk } }"
OPT = "optional { graph npa:graph { ?np np:hasPublicationInfo ?pig } graph ?pig { ?np dct:creator ?by } }"
run([
 ("o1 union + graph link as union + signature/date",   "select * { graph ?g { %s } %s %s } limit 100" % (U3, G3, SD2)),
 ("o2 (o1) + not exists",                              "select * { graph ?g { %s } %s %s %s } limit 100" % (U3, G3, SD2, NE)),
 ("o3 (o2) + optional creator = whole query",          "select * { graph ?g { %s } %s %s %s %s } limit 100" % (U3, G3, SD2, NE, OPT)),
 ("o4 same, forced order with nested sub-selects",     "select * { { select * { { select * { graph ?g { %s } } } %s } } %s %s %s } limit 100" % (U3, G3, SD2, NE, OPT)),
])
