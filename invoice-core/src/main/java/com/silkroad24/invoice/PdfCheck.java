package com.silkroad24.invoice;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.filespecification.*;
import org.apache.pdfbox.text.*;
import static com.silkroad24.invoice.Invoice.*;

final class PdfCheck {
    static void contains(String actual,String expected,String label){if(!expected.isBlank())require(norm(actual).contains(norm(expected)),"PDF mismatch: "+label+" (expected "+expected+")");}
    static void equal(String actual,String expected,String label){require(norm(actual).equals(norm(expected)),"PDF mismatch: "+label+" expected="+expected+" actual="+norm(actual));}
    static String compact(String s){return norm(s).replace(" ","");}
    static void verify(Path pdf,Invoice i,Path report)throws Exception{
        try(var doc=Loader.loadPDF(pdf.toFile())){
            require(!doc.isEncrypted()&&doc.getNumberOfPages()==1,"Expected one unencrypted PDF page");var page=doc.getPage(0);var box=page.getCropBox();require(page.getRotation()==0&&Math.abs(box.getWidth()-595.3)<3&&Math.abs(box.getHeight()-841.9)<3,"Expected portrait A4 page");
            var stripper=new PositionedText();stripper.setSortByPosition(true);String full=stripper.getText(doc);Files.writeString(report,full);
            for(String key:List.of("A4","A6","A7","A8","A9","A12","E3","E4","E5","E8","F12","F13","F14","F15","B14","B15","B16","B17","B18","B28","A40","A41"))contains(full,i.get(key),key);
            // Locate the actual printed table, rather than relying on absolute coordinates.
            // Fail closed when the expected fixed-template layout cannot be identified.
            var areas=new PDFTextStripperByArea();areas.setSortByPosition(true);
            List<Row> rows=rows(stripper.glyphs);
            String[] labels={"Pos.","Art-Nr.","Bezeichnung","Menge","Einheit","Preis/Einh.","Gesamt"};
            String[] fields={"line","article","description","quantity","unit","price","lineTotal"};
            List<Row> headers=rows.stream().filter(r->r.ordered(labels)).toList();
            require(headers.size()==1,"PDF layout: expected one identifiable invoice table header");
            Row header=headers.getFirst();
            Row netRow=uniqueBelow(rows,header.y,"Summe Netto");
            Row grossRow=uniqueBelow(rows,netRow.y,"Endsumme");
            double h=(grossRow.y-netRow.y)/2.0;
            require(h>5&&h<40&&netRow.y-header.y>h,"PDF layout: unexpected totals spacing");
            double scale=(header.x(labels[6])-header.x(labels[0]))/(514.227-21.835);
            require(scale>0.5&&scale<1.6,"PDF layout: unexpected table width");
            // Header alignment differs slightly between columns (e.g. Einheit is centered).
            // Use each header's observed x coordinate, with the original template's padding.
            double[] pad={5,4,3,3,6,3,2};
            double[] x=new double[8];
            for(int k=0;k<7;k++) x[k]=Math.max(0,header.x(labels[k])-pad[k]*scale);
            x[7]=box.getWidth();
            for(int k=0;k<7;k++) require(x[k+1]-x[k]>10,"PDF layout: overlapping columns");
            double detailTop=header.y+h*0.35;
            double detailBottom=netRow.y-h*0.5;
            require(detailBottom>detailTop,"PDF layout: missing detail area");
            for(int k=0;k<7;k++) region(areas,fields[k],x[k],detailTop,x[k+1]-x[k],detailBottom-detailTop);
            region(areas,"net",x[6],netRow.y-h*0.5,x[7]-x[6],h);
            region(areas,"tax",x[6],netRow.y+h*0.5,x[7]-x[6],h);
            region(areas,"gross",x[6],grossRow.y-h*0.5,x[7]-x[6],h);
            region(areas,"taxLabel",x[4],netRow.y+h*0.5,x[6]-x[4],h);
            areas.extractRegions(page);
            StringBuilder details=new StringBuilder("\n--- Table regions ---\n");
            for(String name:areas.getRegions()) details.append(name).append(": ").append(norm(areas.getTextForRegion(name))).append('\n');
            Files.writeString(report,details.toString(),StandardOpenOption.APPEND);
            for(var e:Map.of("line",i.get("A21"),"article",i.get("B21"),"description",i.get("C21"),"quantity",de(i.quantity()),"unit",i.get("E21"),"price",de(i.price()),"lineTotal",de(i.net())).entrySet())equal(areas.getTextForRegion(e.getKey()),e.getValue(),e.getKey());
            for(var e:Map.of("net",de(i.net()),"tax",de(i.tax()),"gross",de(i.gross())).entrySet())equal(areas.getTextForRegion(e.getKey()).replace("€",""),e.getValue(),e.getKey());
            equal(areas.getTextForRegion("taxLabel"),i.get("E24"),"VAT label");require(compact(full).contains(i.iban())&&full.contains(i.bic())&&full.contains(i.vatId()),"PDF payment/tax identifiers mismatch");
        }
    }
    private static final class PositionedText extends PDFTextStripper {
        final List<TextPosition> glyphs=new ArrayList<>();
        PositionedText() throws IOException {super();}
        @Override protected void writeString(String text,List<TextPosition> positions) throws IOException {
            glyphs.addAll(positions);
            super.writeString(text,positions);
        }
    }
    private static final class Row {
        final double y;
        final List<TextPosition> glyphs=new ArrayList<>();
        final StringBuilder text=new StringBuilder();
        final List<Double> xs=new ArrayList<>();
        Row(double y){this.y=y;}
        void finish(){
            glyphs.sort(Comparator.comparingDouble(TextPosition::getX));
            for(TextPosition p:glyphs){
                String chars=compact(Objects.requireNonNullElse(p.getUnicode(),""));
                for(int k=0;k<chars.length();k++){text.append(chars.charAt(k));xs.add((double)p.getX());}
            }
        }
        boolean ordered(String[] labels){
            int start=0;
            for(String label:labels){String token=compact(label);int pos=text.indexOf(token,start);if(pos<0)return false;start=pos+token.length();}
            return true;
        }
        double x(String label){int p=text.indexOf(compact(label));require(p>=0,"PDF layout: missing header "+label);return xs.get(p);}
    }
    private static List<Row> rows(List<TextPosition> glyphs){
        List<TextPosition> sorted=new ArrayList<>(glyphs);
        sorted.sort(Comparator.comparingDouble(TextPosition::getY).thenComparingDouble(TextPosition::getX));
        List<Row> result=new ArrayList<>();
        for(TextPosition glyph:sorted){
            if(result.isEmpty()||Math.abs(result.getLast().y-glyph.getY())>2.5)result.add(new Row(glyph.getY()));
            result.getLast().glyphs.add(glyph);
        }
        for(Row row:result)row.finish();
        return result;
    }
    private static Row uniqueBelow(List<Row> rows,double y,String label){
        List<Row> matches=rows.stream().filter(r->r.y>y&&r.text.indexOf(compact(label))>=0).toList();
        require(matches.size()==1,"PDF layout: missing or ambiguous total label "+label);
        return matches.getFirst();
    }
    private static void region(PDFTextStripperByArea a,String name,double x,double y,double w,double h){a.addRegion(name,new Rectangle2D.Double(x,y,w,h));}
    static void verifyAttachment(Path pdf,byte[] expected)throws Exception{
        try(var doc=Loader.loadPDF(pdf.toFile())){
            var names=doc.getDocumentCatalog().getNames();require(names!=null&&names.getEmbeddedFiles()!=null,"No embedded files");var file=names.getEmbeddedFiles().getValue("factur-x.xml");require(file!=null,"Missing factur-x.xml");var embedded=file.getEmbeddedFileUnicode();if(embedded==null)embedded=file.getEmbeddedFile();require(embedded!=null,"Missing XML stream");byte[] actual;try(var in=embedded.createInputStream()){actual=in.readAllBytes();}require(Arrays.equals(expected,actual),"Embedded XML differs from generated XML");
        }
    }
}
