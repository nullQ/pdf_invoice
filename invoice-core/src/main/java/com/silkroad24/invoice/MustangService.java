package com.silkroad24.invoice;
import java.nio.file.*;
import org.mustangproject.ZUGFeRD.*;
import org.mustangproject.validator.ZUGFeRDValidator;
import org.w3c.dom.Element;
import static com.silkroad24.invoice.Invoice.require;

final class MustangService {
    static void validate(Path input,Path report,boolean pdf)throws Exception{
        var validator=new ZUGFeRDValidator();String result=validator.validate(input.toString());Files.writeString(report,result);var root=Xml.parse(result.getBytes(java.nio.charset.StandardCharsets.UTF_8)).getDocumentElement();
        require(root.getTagName().equals("validation")&&!validator.hasOptionsError()&&validator.wasCompletelyValid(),"Mustang validation failed: "+report);
        // Inspect separate PDF and XML status; the library's overall boolean alone may not include PDF validity.
        require(valid(root)&&valid(Xml.child(root,"xml"))&&(!pdf||valid(Xml.child(root,"pdf"))),"Invalid/missing PDF or XML summary: "+report);
        var nodes=root.getElementsByTagName("warning");require(nodes.getLength()==0,"Mustang warning requires review: "+report);
        require(root.getElementsByTagName("error").getLength()==0 && root.getElementsByTagName("exception").getLength()==0,"Mustang error: "+report);
    }
    private static boolean valid(Element e){var s=Xml.child(e,"summary");return s!=null&&s.getAttribute("status").equals("valid");}
    private static String pdfaValue(org.w3c.dom.Document d,String name){
        String ns="http://www.aiim.org/pdfa/ns/id/";
        var elements=d.getElementsByTagNameNS(ns,name);
        var values=new java.util.HashSet<String>();
        for(int j=0;j<elements.getLength();j++) values.add(elements.item(j).getTextContent().strip());
        var all=d.getElementsByTagName("*");
        for(int j=0;j<all.getLength();j++){
            var e=(Element)all.item(j);
            if(e.hasAttributeNS(ns,name))values.add(e.getAttributeNS(ns,name).strip());
        }
        require(values.size()<=1,"Conflicting PDF/A XMP value: "+name);
        return values.isEmpty()?"missing":values.iterator().next();
    }
    static void combine(Path plain,byte[] xml,Path target)throws Exception{
        // Read actual XMP, not merely the PDF header. Namespace-aware DOM supports
        // both RDF attributes and element representations of PDF/A identification.
        try (var doc=org.apache.pdfbox.Loader.loadPDF(plain.toFile())) {
            var metadata=doc.getDocumentCatalog().getMetadata();
            require(metadata!=null,"Source PDF has no XMP metadata: "+plain);
            byte[] data;
            try(var in=metadata.createInputStream()){data=in.readAllBytes();}
            var xmp=Xml.parse(data);
            String part=pdfaValue(xmp,"part"), level=pdfaValue(xmp,"conformance");
            require("3".equals(part)&&"B".equalsIgnoreCase(level),
                "Expected PDF/A-3b; actual PDF/A part="+part+", conformance="+level+". Check libreoffice.log and source-xmp.xml.");
        }
        try(IZUGFeRDExporter exporter=new ZUGFeRDExporterFromA3().load(plain.toString())){
            exporter.setProducer("pdf_invoice Java").setCreator("pdf_invoice").setZUGFeRDVersion(2).setConformanceLevel(PDFAConformanceLevel.BASIC).setProfile(Profiles.getByName("EN16931"));exporter.setXML(xml);exporter.export(target.toString());
        }
        require(Files.isRegularFile(target),"Mustang did not produce PDF");
    }
}
