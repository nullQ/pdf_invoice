package com.silkroad24.invoice.web;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.*;
@RestController
@RequestMapping("/api")
public class InvoiceController {
    private final JobStore store;
    public InvoiceController(JobStore store){this.store=store;}
    @GetMapping("/csrf") public Map<String,String> csrf(CsrfToken token){return Map.of("headerName",token.getHeaderName(),"token",token.getToken());}
    @GetMapping("/files") public List<String> files()throws Exception{return store.inbox();}
    @GetMapping("/jobs") public List<JobStore.Job> jobs()throws Exception{return store.recent();}
    @GetMapping("/jobs/{id}") public JobStore.Job job(@PathVariable String id)throws Exception{return store.get(id);}
    @PostMapping(value="/invoices/generate",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<JobStore.Job> generate(@RequestParam("file") MultipartFile file,@RequestParam(value="serviceDate",required=false) String date)throws Exception{return response(store.upload(file,date));}
    @PostMapping(value="/invoices/local",consumes=MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<JobStore.Job> local(@RequestParam String filename,@RequestParam(value="serviceDate",required=false) String date)throws Exception{return response(store.local(filename,date));}
    private ResponseEntity<JobStore.Job> response(JobStore.Job j){return ResponseEntity.status(j.state().equals("APPROVED")?201:422).body(j);}
    @GetMapping("/invoices/{id}/{kind:pdf|xml|report}") public ResponseEntity<FileSystemResource> download(@PathVariable String id,@PathVariable String kind)throws Exception{
        var path=store.download(id,kind);return ResponseEntity.ok().contentType(kind.equals("pdf")?MediaType.APPLICATION_PDF:MediaType.APPLICATION_XML)
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(path.getFileName().toString(),StandardCharsets.UTF_8).build().toString())
            .cacheControl(CacheControl.noStore()).body(new FileSystemResource(path));
    }
    @ExceptionHandler(IllegalArgumentException.class) public ResponseEntity<Map<String,String>> bad(IllegalArgumentException e){return ResponseEntity.badRequest().body(Map.of("message",Objects.toString(e.getMessage(),"Invalid request")));}
    @ExceptionHandler(NoSuchElementException.class) public ResponseEntity<Map<String,String>> missing(){return ResponseEntity.status(404).body(Map.of("message","Not found"));}
    @ExceptionHandler(JobStore.Busy.class) public ResponseEntity<Map<String,String>> busy(){return ResponseEntity.status(429).header("Retry-After","5").body(Map.of("message","Another invoice is being generated. Retry later."));}
}
