package com.silkroad24.invoice;
import java.nio.file.*;
import java.util.*;
public class CoreSmoke {
    static void expectBlocked(Runnable r,String text){try{r.run();throw new AssertionError("Expected rejection: "+text);}catch(IllegalArgumentException ex){System.out.println("PASS blocked "+text+": "+ex.getMessage());}}
    public static void main(String[] args)throws Exception{
        Path source=Path.of(args[0]),dir=Path.of(args[1]);Files.createDirectories(dir);
        var c=ExcelTemplate.readCells(source);expectBlocked(()->Invoice.from(c,null),"missing service date");
        var i=Invoice.from(c,"17.09.2026"); // Synthetic test date only, not a confirmed business date.
        if(!i.taxFormatRepaired()||!i.gross().toPlainString().equals("6646.15"))throw new AssertionError("Sample amounts");
        var bad=new HashMap<>(c);bad.put("G25","€ 6.646,14");expectBlocked(()->Invoice.from(bad,"17.09.2026"),"gross mismatch");
        bad.put("G25",c.get("G25"));bad.put("G24","€ 1.061,16");expectBlocked(()->Invoice.from(bad,"17.09.2026"),"VAT mismatch");
        expectBlocked(()->Invoice.from(c,"31.02.2026"),"invalid date");expectBlocked(()->Invoice.from(c,"19.09.2026"),"future service date relative to issue");
        byte[] xml=CiiXml.generate(i);Xml.parse(xml);Files.write(dir.resolve("factur-x.xml"),xml);Path prepared=dir.resolve("invoice.xlsx");ExcelTemplate.prepare(source,prepared,i);
        var updated=ExcelTemplate.readCells(prepared);if(!updated.get("B18").equals("17.09.2026")||!updated.get("G24").equals("€ 1.061,15"))throw new AssertionError("Prepared workbook data");
        Path pdf=LibreOffice.convert("libreoffice",prepared,dir,dir.resolve("libreoffice.log"));System.out.println("PASS generated test XML, temporary workbook, PDF/A-3 input: "+pdf);
    }
}
