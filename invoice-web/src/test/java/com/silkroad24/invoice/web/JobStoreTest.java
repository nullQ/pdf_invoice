package com.silkroad24.invoice.web;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class JobStoreTest {
    @TempDir Path temp;
    @Test void pathsAndFailedJobsAreIsolated() throws Exception {
        var store=new JobStore(temp.toString(),"not-called");
        assertThrows(IllegalArgumentException.class,()->store.local("../bad.xlsx",null));
        assertThrows(IllegalArgumentException.class,()->store.local("..\\bad.xlsx",null));
        assertThrows(IllegalArgumentException.class,()->store.local("bad.pdf",null));
        assertThrows(java.util.NoSuchElementException.class,()->store.get("../"));
        Files.writeString(temp.resolve("xlsx/invalid.xlsx"),"not a ZIP");
        assertEquals(java.util.List.of("invalid.xlsx"),store.inbox());
        var j=store.local("invalid.xlsx",null);
        assertEquals("BLOCKED",j.state());
        assertEquals(j,store.get(j.id()));
        assertThrows(java.util.NoSuchElementException.class,()->store.download(j.id(),"pdf"));
        assertEquals(1,new JobStore(temp.toString(),"").recent().size());
    }
}
