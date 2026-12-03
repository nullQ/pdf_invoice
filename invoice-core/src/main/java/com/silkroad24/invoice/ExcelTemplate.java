package com.silkroad24.invoice;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.w3c.dom.*;
import static com.silkroad24.invoice.Invoice.require;

/** Fixed Sheet4 OOXML adapter: changes only two XML parts, preserving logo and formatting. */
final class ExcelTemplate {
    static final String NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    static final String SHEET="xl/worksheets/sheet1.xml", BOOK="xl/workbook.xml";
    static final Set<String> ALLOWED=Set.of("E3","A4","E4","A5","E5","A6","E6","A7","E7","A8","E8","A9","E9","A12","E12","F12","E13","F13","A14","B14","E14","F14","A15","B15","E15","F15","A16","B16","A17","B17","A18","B18","A20","B20","C20","D20","E20","F20","G20","A21","B21","C21","D21","E21","F21","G21","E23","G23","E24","G24","E25","G25","B28","A29","A40","A41");
    static Document read(ZipFile z,String part)throws Exception{var e=z.getEntry(part);require(e!=null,"Missing XLSX part: "+part);try(var in=z.getInputStream(e)){return Xml.parse(in.readNBytes(8_000_001));}}
    static String rich(Element e){if(e==null)return "";var sb=new StringBuilder();for(Element x:Xml.all(e,NS,"t"))sb.append(x.getTextContent());return sb.toString();}
    static Map<String,String> readCells(Path path)throws Exception {
        require(Files.size(path)<10_000_000,"XLSX exceeds 10 MB limit");
        try(var z=new ZipFile(path.toFile())){
            long total=0;var seen=new HashSet<String>();for(var e:Collections.list(z.entries())){require(seen.add(e.getName()),"Duplicate ZIP entry");require(e.getSize()>=0&&e.getSize()<=8_000_000,"Oversize XLSX entry");total+=e.getSize();require(total<=40_000_000,"Oversize workbook");require(!e.getName().startsWith("xl/externalLinks/")&&!e.getName().contains("vbaProject")&&!e.getName().startsWith("xl/embeddings/"),"External links/macros/embedded objects not supported");}
            // Reject external relationships except the template's mailto hyperlinks.
            for(var entry:Collections.list(z.entries())) if(entry.getName().endsWith(".rels")) {
                for(var relationship:Xml.children(read(z,entry.getName()).getDocumentElement())) {
                    String target=relationship.getAttribute("Target"), type=relationship.getAttribute("Type");
                    if(relationship.getAttribute("TargetMode").equalsIgnoreCase("External") || target.matches("(?i)^[a-z][a-z0-9+.-]*:.*"))
                        require(type.endsWith("/hyperlink") && target.toLowerCase(Locale.ROOT).startsWith("mailto:"),"External workbook relationship not allowed");
                }
            }
            var book=read(z,BOOK);var sheets=Xml.all(book.getDocumentElement(),NS,"sheet");require(sheets.size()==1&&sheets.getFirst().getAttribute("name").equals("Sheet4")&&!sheets.getFirst().getAttribute("state").matches("hidden|veryHidden"),"Only one visible Sheet4 is supported");
            String rid=sheets.getFirst().getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships","id");
            var rel=read(z,"xl/_rels/workbook.xml.rels");var rels=Xml.children(rel.getDocumentElement()).stream().filter(x->x.getAttribute("Id").equals(rid)).toList();require(rels.size()==1&&Set.of("worksheets/sheet1.xml","/xl/worksheets/sheet1.xml").contains(rels.getFirst().getAttribute("Target")),"Unexpected worksheet target");
            var ss=new ArrayList<String>();if(z.getEntry("xl/sharedStrings.xml")!=null)for(var si:Xml.all(read(z,"xl/sharedStrings.xml").getDocumentElement(),NS,"si"))ss.add(rich(si));
            var sh=read(z,SHEET).getDocumentElement();var cells=new TreeMap<String,String>();
            for(var row:Xml.all(sh,NS,"row"))require(!Set.of("1","true").contains(row.getAttribute("hidden")),"Hidden row not supported");
            for(var col:Xml.all(sh,NS,"col"))require(!Set.of("1","true").contains(col.getAttribute("hidden")),"Hidden column not supported");
            for(var cell:Xml.all(sh,NS,"c")){
                String key=cell.getAttribute("r"), t=cell.getAttribute("t"), v=Xml.text(Xml.child(cell,"v"));
                require(Xml.child(cell,"f")==null,"Formula cells are unsupported in this fixed-template version: "+key);require(!t.equals("e"),"Excel error: "+key);
                if(t.equals("s"))v=ss.get(Integer.parseInt(v));else if(t.equals("inlineStr"))v=rich(Xml.child(cell,"is"));else if(!v.isBlank()&&(t.isEmpty()||t.equals("n")))throw new IllegalArgumentException("Use text cells in the supplied German format: "+key);
                v=v.strip();require(!cells.containsKey(key),"Duplicate cell "+key);cells.put(key,v);require(v.isBlank()||ALLOWED.contains(key),"Unexpected populated cell: "+key);
            }
            for(var e:Map.of("A20","Pos.","G20","Gesamt (€)","E23","Summe Netto","E25","Endsumme","A14","Rechnungs-Nr.:","E12","Rechnungsdatum:","A15","Auftrags-Nr.:","A16","Kunden-Nr.:","A17","Bestell-Nr.:").entrySet()){
                require(cells.getOrDefault(e.getKey(),"").equals(e.getValue()),"Unexpected label: "+e.getKey());
            }
            require(cells.getOrDefault("A29","").isBlank(),"Unmapped note in A29");require(cells.getOrDefault("A18","").isBlank()||cells.get("A18").equals("Leistungsdatum:"),"Unexpected A18 label");return cells;
        }
    }
    static Element elem(Document d,String name){return d.createElementNS(NS,name);}
    static void set(Document d,String address,String value){
        var data=Xml.child(d.getDocumentElement(),"sheetData");String rn=address.replaceAll("[A-Z]", "");Element row=Xml.children(data).stream().filter(x->rn.equals(x.getAttribute("r"))).findFirst().orElse(null);
        if(row==null){row=elem(d,"row");row.setAttribute("r",rn);Element before=null;for(var r:Xml.children(data))if(Integer.parseInt(r.getAttribute("r"))>Integer.parseInt(rn)){before=r;break;}data.insertBefore(row,before);}
        Element c=Xml.children(row).stream().filter(x->address.equals(x.getAttribute("r"))).findFirst().orElse(null);
        if(c==null){c=elem(d,"c");c.setAttribute("r",address);Element before=null;for(var x:Xml.children(row))if(x.getAttribute("r").compareTo(address)>0){before=x;break;}row.insertBefore(c,before);}
        while(c.hasChildNodes())c.removeChild(c.getFirstChild());c.setAttribute("t","inlineStr");var is=Xml.add(c,NS,"is",null);Xml.add(is,NS,"t",value);
    }
    static void prepare(Path source,Path dest,Invoice i)throws Exception{
        try(var z=new ZipFile(source.toFile());var out=new ZipOutputStream(Files.newOutputStream(dest,StandardOpenOption.CREATE_NEW))){
            var sh=read(z,SHEET);var root=sh.getDocumentElement();var pr=Xml.child(root,"sheetPr");if(pr==null){pr=elem(sh,"sheetPr");root.insertBefore(pr,root.getFirstChild());}var ps=Xml.child(pr,"pageSetUpPr");if(ps==null)ps=Xml.add(pr,NS,"pageSetUpPr",null);ps.setAttribute("fitToPage","1");ps.setAttribute("autoPageBreaks","0");
            var setup=Xml.child(root,"pageSetup");require(setup!=null,"Missing page setup");setup.removeAttribute("scale");setup.setAttribute("fitToWidth","1");setup.setAttribute("fitToHeight","1");setup.setAttribute("paperSize","9");setup.setAttribute("orientation","portrait");setup.setAttribute("copies","1");
            for(String a:List.of("rowBreaks","colBreaks")){var b=Xml.child(root,a);if(b!=null)root.removeChild(b);}
            set(sh,"A18",i.get("A18"));set(sh,"B18",i.get("B18"));set(sh,"G24",i.get("G24"));
            var book=read(z,BOOK);var br=book.getDocumentElement();var names=Xml.child(br,"definedNames");if(names==null){names=elem(book,"definedNames");br.insertBefore(names,Xml.child(br,"sheets").getNextSibling());}for(var e:Xml.children(names))if(e.getAttribute("name").equals("_xlnm.Print_Area"))names.removeChild(e);var name=Xml.add(names,NS,"definedName","'Sheet4'!$A$1:$G$41");name.setAttribute("name","_xlnm.Print_Area");name.setAttribute("localSheetId","0");
            var updates=Map.of(SHEET,Xml.bytes(sh),BOOK,Xml.bytes(book));for(var e:Collections.list(z.entries())){out.putNextEntry(new ZipEntry(e.getName()));if(updates.containsKey(e.getName()))out.write(updates.get(e.getName()));else try(var in=z.getInputStream(e)){in.transferTo(out);}out.closeEntry();}
        }
    }
}
