package com.silkroad24.invoice;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import static com.silkroad24.invoice.Invoice.require;

final class Processor {
    final Path root,input,output,logs;final String office;
    Processor(Path root)throws Exception{this(root,null);}
    Processor(Path root,String officeOverride)throws Exception{
        this.root=root.toRealPath();input=Files.createDirectories(root.resolve("xlsx")).toRealPath();output=Files.createDirectories(root.resolve("pdf")).toRealPath();logs=Files.createDirectories(root.resolve("logs")).toRealPath();var props=new Properties();var config=root.resolve("config.properties");if(Files.exists(config))try(var r=Files.newBufferedReader(config)){props.load(r);}String defaultOffice=System.getProperty("os.name").startsWith("Windows")?"C:/Program Files/LibreOffice/program/soffice.com":"libreoffice";office=(officeOverride==null?props.getProperty("libreoffice.path",defaultOffice):officeOverride).strip();require(!office.isBlank(),"LibreOffice path is missing");
    }
    Path check(Path source)throws Exception{source=source.toRealPath();require(source.getParent().equals(input)&&source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xlsx")&&!source.getFileName().toString().startsWith("~$"),"Select an XLSX file directly inside xlsx/");require(Files.isRegularFile(source),"Not a regular file");return source;}
    Path generate(Path source,String confirmedDate,Consumer<String> status)throws Exception{
        source=check(source);String base=source.getFileName().toString().replaceFirst("(?i)\\.xlsx$","");Path dest=output.resolve(base+".pdf");require(!Files.exists(dest),"PDF already exists; no overwrite: "+dest);
        Path log=Files.createTempDirectory(logs,"run-");Path temp=Files.createTempDirectory("pdf_invoice-");try{
            // Snapshot input once, and use that immutable local snapshot for both representations.
            Path snap=temp.resolve("source.xlsx");Files.copy(source,snap);Invoice i=Invoice.from(ExcelTemplate.readCells(snap),confirmedDate);status.accept("Data checked: "+i.get("B14"));if(i.taxFormatRepaired())status.accept("VAT typo corrected in temporary copy: "+i.get("G24"));
            byte[] xml=CiiXml.generate(i);Path xmlFile=temp.resolve("factur-x.xml");Files.write(xmlFile,xml);MustangService.validate(xmlFile,log.resolve("xml-validation.xml"),false);status.accept("XML validation passed");
            Path prepared=temp.resolve("invoice.xlsx");ExcelTemplate.prepare(snap,prepared,i);Path plain=LibreOffice.convert(office,prepared,temp,log.resolve("libreoffice.log"));// Keep the intermediate PDF and XMP only in the restricted task log directory.
            Files.copy(plain,log.resolve("source.pdf"));
            try(var doc=org.apache.pdfbox.Loader.loadPDF(plain.toFile())){
                var metadata=doc.getDocumentCatalog().getMetadata();
                if(metadata!=null)try(var in=metadata.createInputStream()){Files.copy(in,log.resolve("source-xmp.xml"));}
            }
            PdfCheck.verify(plain,i,log.resolve("plain-text.txt"));status.accept("Excel/PDF field checks passed");
            Path finalPdf=temp.resolve("final.pdf");MustangService.combine(plain,xml,finalPdf);MustangService.validate(finalPdf,log.resolve("pdf-validation.xml"),true);PdfCheck.verify(finalPdf,i,log.resolve("final-text.txt"));PdfCheck.verifyAttachment(finalPdf,xml);status.accept("Embedded XML and PDF validated");
            Files.write(log.resolve("factur-x.xml"),xml);Files.writeString(log.resolve("source.txt"),source+"\nInvoice: "+i.get("B14")+"\nService date: "+i.service()+"\nVAT format repaired: "+i.taxFormatRepaired()+"\n");
            Path stage=Files.createTempFile(output,".pending-",".tmp");try{Files.copy(finalPdf,stage,StandardCopyOption.REPLACE_EXISTING);Files.move(stage,dest);}finally{Files.deleteIfExists(stage);}return dest;
        }catch(Exception e){try(var w=new java.io.PrintWriter(Files.newBufferedWriter(log.resolve("error.txt")))){e.printStackTrace(w);}throw e;}finally{try(var files=Files.walk(temp)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}catch(Exception ignored){}}
    }
}
