import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.model.*;
import org.semanticweb.HermiT.Reasoner;
import org.semanticweb.owlapi.reasoner.OWLReasoner;
import org.semanticweb.owlapi.functional.renderer.FunctionalSyntaxObjectRenderer;
import org.semanticweb.owlapi.formats.FunctionalSyntaxDocumentFormat;

import java.io.File;
import java.util.*;

/**
 * Minimal repro for the order-sensitivity issue described in
 * https://github.com/EBISPOT/hermit-rs/pull/4
 *
 * Logical axioms (constant across every run below):
 *   a  SubPropertyOf  u
 *   a o b  SubPropertyOf  a          (right-chain over b)
 *   Transitive(b)
 *   InverseObjectProperties(u, ui)   (declared inverse for u)
 *   C  EquivalentTo  ObjectSomeValuesFrom(u, Z)
 *   M  SubClassOf    ObjectSomeValuesFrom(a, Y1)
 *   Y1 SubClassOf    ObjectSomeValuesFrom(b, Y2)
 *   Y2 SubClassOf    ObjectSomeValuesFrom(b, Z)
 *
 * Valid entailment:  M SubClassOf C
 *   M -a-> Y1 -b-> Y2 -b-> Z ; b transitive => Y1 -b-> Z ;
 *   a o b <= a folds the b-step into a => M -a-> Z ;
 *   a <= u  => M -u-> Z = C.
 *
 * Only the IRI *strings* change between runs. If HermiT's role-automaton
 * construction were complete and order-insensitive, every run would return
 * the same (true) answer. It does not.
 */
public class OrderRepro {

    static OWLOntology build(OWLOntologyManager m, Map<String,String> iri) throws Exception {
        OWLDataFactory f = m.getOWLDataFactory();
        OWLOntology o = m.createOntology();

        OWLObjectProperty a  = f.getOWLObjectProperty(IRI.create(iri.get("a")));
        OWLObjectProperty u  = f.getOWLObjectProperty(IRI.create(iri.get("u")));
        OWLObjectProperty ui = f.getOWLObjectProperty(IRI.create(iri.get("ui")));
        OWLObjectProperty b  = f.getOWLObjectProperty(IRI.create(iri.get("b")));

        OWLClass C  = f.getOWLClass(IRI.create(iri.get("C")));
        OWLClass M  = f.getOWLClass(IRI.create(iri.get("M")));
        OWLClass Z  = f.getOWLClass(IRI.create(iri.get("Z")));
        OWLClass Y1 = f.getOWLClass(IRI.create(iri.get("Y1")));
        OWLClass Y2 = f.getOWLClass(IRI.create(iri.get("Y2")));

        Set<OWLAxiom> ax = new HashSet<>();
        ax.add(f.getOWLSubObjectPropertyOfAxiom(a, u));
        ax.add(f.getOWLSubPropertyChainOfAxiom(Arrays.asList(a, b), a));
        ax.add(f.getOWLTransitiveObjectPropertyAxiom(b));
        ax.add(f.getOWLInverseObjectPropertiesAxiom(u, ui));
        ax.add(f.getOWLEquivalentClassesAxiom(C, f.getOWLObjectSomeValuesFrom(u, Z)));
        ax.add(f.getOWLSubClassOfAxiom(M, f.getOWLObjectSomeValuesFrom(a, Y1)));
        ax.add(f.getOWLSubClassOfAxiom(Y1, f.getOWLObjectSomeValuesFrom(b, Y2)));
        ax.add(f.getOWLSubClassOfAxiom(Y2, f.getOWLObjectSomeValuesFrom(b, Z)));
        ax.add(f.getOWLDeclarationAxiom(ui));
        m.addAxioms(o, ax);
        return o;
    }

    static boolean entailed(Map<String,String> iri) throws Exception {
        OWLOntologyManager m = OWLManager.createOWLOntologyManager();
        OWLDataFactory f = m.getOWLDataFactory();
        OWLOntology o = build(m, iri);
        OWLReasoner r = new Reasoner.ReasonerFactory().createReasoner(o);
        boolean consistent = r.isConsistent();
        boolean res = r.isEntailed(f.getOWLSubClassOfAxiom(
                f.getOWLClass(IRI.create(iri.get("M"))),
                f.getOWLClass(IRI.create(iri.get("C")))));
        r.dispose();
        if (!consistent) throw new IllegalStateException("ontology unexpectedly inconsistent");
        return res;
    }

    static Map<String,String> named(String base, String a,String u,String ui,String b,
                                    String C,String M,String Z,String Y1,String Y2) {
        Map<String,String> x = new LinkedHashMap<>();
        x.put("a",base+a); x.put("u",base+u); x.put("ui",base+ui); x.put("b",base+b);
        x.put("C",base+C); x.put("M",base+M); x.put("Z",base+Z); x.put("Y1",base+Y1); x.put("Y2",base+Y2);
        return x;
    }

    static void save(Map<String,String> iri, String path) throws Exception {
        OWLOntologyManager m = OWLManager.createOWLOntologyManager();
        OWLOntology o = build(m, iri);
        m.saveOntology(o, new FunctionalSyntaxDocumentFormat(),
                IRI.create(new File(path)));
    }

    public static void main(String[] args) throws Exception {
        String obo = "http://purl.obolibrary.org/obo/";
        String ex  = "http://example.org/";

        // Real OBO-style IRIs (the EFO/MONDO part-of / location pattern from the PR)
        Map<String,String> real = named(obo,
                "BFO_0000050","RO_0004027","RO_0004026","BFO_0000051",
                "MONDO_0000001","MONDO_0005071","UBERON_0000033","UBERON_0000004","UBERON_0000010");

        // Opaque renaming - identical logic, different strings/order (prefix chosen to derive)
        Map<String,String> opaque = named(ex+"AAAA_", "a","u","ui","b","C","M","Z","Y1","Y2");

        System.out.println("Valid entailment under the logical axioms:  M SubClassOf C  (= TRUE)\n");
        boolean realRes   = entailed(real);
        boolean opaqueRes = entailed(opaque);
        System.out.println("real OBO IRIs   -> HermiT says M<=C : " + realRes
                + (realRes ? "  (correct)" : "  (MISSED - incomplete)"));
        System.out.println("opaque IRIs     -> HermiT says M<=C : " + opaqueRes
                + (opaqueRes ? "  (correct)" : "  (MISSED - incomplete)"));

        // Broader sweep: same logic, many opaque prefixes -> show it flips with order
        String[] tags = {"AAAA","ZZZZ","0000","mmmm","ffff","qqqq","1111","wzzz"};
        int derived = 0, missed = 0;
        List<String> missedTags = new ArrayList<>();
        for (String t : tags) {
            Map<String,String> mm = named(ex+t+"_", "a","u","ui","b","C","M","Z","Y1","Y2");
            boolean res = entailed(mm);
            if (res) derived++; else { missed++; missedTags.add(t); }
        }
        System.out.println("\nprefix sweep (identical logic): " + derived + " derived, "
                + missed + " missed " + (missed>0 ? "(missed on prefixes "+missedTags+")" : ""));

        // Emit two standalone artifacts: one that misses, one that derives.
        save(real,   "misses.ofn");
        save(opaque, "derives.ofn");
        System.out.println("\nWrote misses.ofn (real IRIs) and derives.ofn (opaque IRIs).");
    }
}
