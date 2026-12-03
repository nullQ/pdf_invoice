package com.silkroad24.invoice;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import static com.silkroad24.invoice.Invoice.require;

final class LibreOffice {
    static Path convert(String command,Path workbook,Path work,Path log)throws Exception {
        String base=workbook.getFileName().toString().replaceFirst("(?i)\\.xlsx$","");Path pdf=work.resolve(base+".pdf");require(!Files.exists(pdf),"Temporary PDF already exists");
        // Set PDF/A-3b in a fresh, task-specific profile; no JSON quoting on Windows.
        Path profile=work.resolve("lo-profile");
        Path user=Files.createDirectories(profile.resolve("user"));
        Files.writeString(user.resolve("registrymodifications.xcu"), """
            <?xml version="1.0" encoding="UTF-8"?>
            <oor:items xmlns:oor="http://openoffice.org/2001/registry">
              <item oor:path="/org.openoffice.Office.Common/Filter/PDF/Export">
                <prop oor:name="SelectPdfVersion" oor:op="fuse"><value>3</value></prop>
              </item>
            </oor:items>
            """, java.nio.charset.StandardCharsets.UTF_8);
        var p=new ProcessBuilder(command,"-env:UserInstallation="+profile.toUri().toASCIIString(),"--headless","--nologo","--nodefault","--norestore","--convert-to","pdf:calc_pdf_Export","--outdir",work.toString(),workbook.toString()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try{p.getOutputStream().close();if(!p.waitFor(180,TimeUnit.SECONDS)){p.descendants().forEach(ProcessHandle::destroyForcibly);p.destroyForcibly();throw new IllegalStateException("LibreOffice timeout");}require(p.exitValue()==0&&Files.isRegularFile(pdf)&&Files.size(pdf)>1000,"LibreOffice conversion failed: "+log);return pdf;}finally{if(p.isAlive())p.destroyForcibly();}
    }
}
