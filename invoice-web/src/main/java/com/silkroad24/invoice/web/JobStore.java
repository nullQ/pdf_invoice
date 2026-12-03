package com.silkroad24.invoice.web;

import com.silkroad24.invoice.InvoiceEngine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.function.Consumer;

@Service
public class JobStore {
    private static final long MAX=9_999_999;
    private final Path data,inbox,jobs,registry;
    private final String office;
    private final Semaphore slots=new Semaphore(1,true); // conservative: one validator/converter at a time
    private final InvoiceEngine engine=new InvoiceEngine();
    public static final class Job {
        private final String id;
        private final String name;
        private final String state;
        private final String message;
        private final String created;
        private final String invoiceNumber;
        private final String serviceDate;
        public Job(String id, String name, String state, String message, String created, String invoiceNumber, String serviceDate) {
            this.id = id;
            this.name = name;
            this.state = state;
            this.message = message;
            this.created = created;
            this.invoiceNumber = invoiceNumber;
            this.serviceDate = serviceDate;
        }
        public String id() { return id; }
        public String name() { return name; }
        public String state() { return state; }
        public String message() { return message; }
        public String created() { return created; }
        public String invoiceNumber() { return invoiceNumber; }
        public String serviceDate() { return serviceDate; }
        public String getId() { return id; }
        public String getName() { return name; }
        public String getState() { return state; }
        public String getMessage() { return message; }
        public String getCreated() { return created; }
        public String getInvoiceNumber() { return invoiceNumber; }
        public String getServiceDate() { return serviceDate; }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Job)) return false;
            Job j = (Job) other;
            return Objects.equals(id,j.id) && Objects.equals(name,j.name) && Objects.equals(state,j.state)
                && Objects.equals(message,j.message) && Objects.equals(created,j.created)
                && Objects.equals(invoiceNumber,j.invoiceNumber) && Objects.equals(serviceDate,j.serviceDate);
        }
        @Override public int hashCode() { return Objects.hash(id,name,state,message,created,invoiceNumber,serviceDate); }

    }
    public static final class Busy extends RuntimeException { public Busy(){super("Another invoice is being generated. Retry later.");} }
    public JobStore(@Value("${invoice.data-dir}") String root,@Value("${invoice.libreoffice-path:}") String office) throws IOException {
        data=Files.createDirectories(Path.of(root).toAbsolutePath().normalize()).toRealPath();
        inbox=Files.createDirectories(data.resolve("xlsx"));jobs=Files.createDirectories(data.resolve("jobs"));registry=Files.createDirectories(data.resolve("registry"));
        this.office=office.isBlank()?null:office;
    }
    static String name(String name) {
        if(name==null || name.length()>180 || name.startsWith(".") || name.startsWith("~$") || !name.toLowerCase(Locale.ROOT).endsWith(".xlsx") || name.length()<=5 || name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*")) throw new IllegalArgumentException("Invalid XLSX filename");
        return name;
    }
    public List<String> inbox() throws IOException {
        try(var list=Files.list(inbox)){return list.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).map(p->p.getFileName().toString()).filter(n->{try{name(n);return true;}catch(Exception e){return false;}}).sorted().limit(500).toList();}
    }
    public Job upload(MultipartFile file,String date) throws Exception {
        if(file==null||file.isEmpty()||file.getSize()>MAX) throw new IllegalArgumentException("XLSX required, max 10 MB");
        String n=name(file.getOriginalFilename());
        try(var stream=file.getInputStream()){return generate(n,stream,date);}
    }
    public Job local(String filename,String date) throws Exception {
        String n=name(filename);Path p=inbox.resolve(n);
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>MAX) throw new IllegalArgumentException("File not found in server xlsx directory or exceeds 10 MB");
        try(var stream=Files.newInputStream(p,LinkOption.NOFOLLOW_LINKS)){return generate(n,stream,date);}
    }
    private Job generate(String n,InputStream stream,String date) throws Exception {
        if(!slots.tryAcquire())throw new Busy();
        Path claim=null;boolean committed=false;Path root=null;Job j=null;
        try {
            String id=UUID.randomUUID().toString();root=Files.createDirectory(jobs.resolve(id));
            j=new Job(id,n,"RUNNING","Processing",Instant.now().toString(),"",""); save(root,j);
            Path src=Files.createDirectory(root.resolve("xlsx")).resolve(n);
            try(var out=Files.newOutputStream(src,StandardOpenOption.CREATE_NEW)){byte[] b=new byte[8192];long count=0;for(int k;(k=stream.read(b))!=-1;){count+=k;if(count>MAX)throw new IllegalArgumentException("XLSX exceeds 10 MB");out.write(b,0,k);}}
            var preview=engine.inspect(src,date==null||date.isBlank()?null:date.strip());
            j=new Job(id,n,"RUNNING","Validating",j.created(),preview.number(),preview.serviceDate());save(root,j);
            String key=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((preview.seller().strip().toUpperCase(Locale.ROOT)+"\n"+preview.number().strip().toUpperCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8)));
            Path marker=registry.resolve(key+".txt");
            try{Files.writeString(marker,id+"\n"+preview.number(),StandardOpenOption.CREATE_NEW);}catch(FileAlreadyExistsException e){throw new IllegalArgumentException("Duplicate invoice number or pending claim; contact finance/IT");}
            claim=marker;
            Path progress=root.resolve("progress.log");Consumer<String> logger=s->{try{Files.writeString(progress,Instant.now()+" "+s+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}catch(IOException e){throw new UncheckedIOException(e);}};
            Path pdf=engine.generate(root,src,date==null||date.isBlank()?null:date.strip(),office,logger);
            committed=true; // never release duplicate claim after a PDF is generated
            if(!Files.isRegularFile(pdf))throw new IOException("Output missing");
            j=new Job(id,n,"APPROVED","All configured validations passed",j.created(),preview.number(),preview.serviceDate());save(root,j);return j;
        }catch(Exception e){
            if(root==null||j==null)throw e;
            // Keep claim if output may have been published, even if a later metadata write failed.
            if(!committed){Path possible=root.resolve("pdf").resolve(n.substring(0,n.length()-5)+".pdf");committed=Files.exists(possible);}
            if(claim!=null&&!committed)Files.deleteIfExists(claim);
            String msg=e instanceof IllegalArgumentException?Objects.toString(e.getMessage(),"Validation failed"):"Processing failed; see job logs on server.";
            Files.writeString(root.resolve("failure.log"),e.toString());
            j=new Job(j.id(),n,"BLOCKED",msg,j.created(),j.invoiceNumber(),j.serviceDate());save(root,j);return j;
        }finally{slots.release();}
    }
    private void save(Path root,Job j)throws IOException {
        var p=new Properties();p.setProperty("id",j.id());p.setProperty("name",j.name());p.setProperty("state",j.state());p.setProperty("message",j.message());p.setProperty("created",j.created());p.setProperty("number",j.invoiceNumber());p.setProperty("date",j.serviceDate());
        Path tmp=Files.createTempFile(root,"meta-",".tmp");try{try(var w=Files.newBufferedWriter(tmp)){p.store(w,"pdf_invoice job");}try{Files.move(tmp,root.resolve("job.properties"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,root.resolve("job.properties"),StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}
    }
    private Path root(String id){try{if(!UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException();}catch(Exception e){throw new NoSuchElementException("Job not found");}Path p=jobs.resolve(id);if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new NoSuchElementException("Job not found");return p;}
    public Job get(String id)throws IOException {
        Path p=root(id).resolve("job.properties");if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new NoSuchElementException("Job not found");var m=new Properties();try(var r=Files.newBufferedReader(p)){m.load(r);}return new Job(id,m.getProperty("name"),m.getProperty("state"),m.getProperty("message"),m.getProperty("created"),m.getProperty("number",""),m.getProperty("date",""));
    }
    public List<Job> recent()throws IOException {
        var result=new ArrayList<Job>();try(var list=Files.list(jobs)){for(var p:list.toList()){try{result.add(get(p.getFileName().toString()));}catch(NoSuchElementException ignored){}}}return result.stream().sorted(Comparator.comparing(Job::created).reversed()).limit(100).toList();
    }
    public Path download(String id,String kind)throws IOException {
        Job j=get(id);Path root=root(id);if(!j.state().equals("APPROVED"))throw new NoSuchElementException("Approved invoice not found");
        Path p;
        if(kind.equals("pdf"))p=root.resolve("pdf").resolve(name(j.name()).substring(0,j.name().length()-5)+".pdf");
        else{String file=switch(kind){case "xml"->"factur-x.xml";case "report"->"pdf-validation.xml";default->throw new NoSuchElementException("Unknown artifact");};try(var dirs=Files.list(root.resolve("logs"))){p=dirs.filter(x->Files.isDirectory(x,LinkOption.NOFOLLOW_LINKS)).map(x->x.resolve(file)).filter(x->Files.isRegularFile(x,LinkOption.NOFOLLOW_LINKS)).findFirst().orElseThrow(()->new NoSuchElementException("Artifact not found"));}}
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new NoSuchElementException("Artifact not found");return p;
    }
}
