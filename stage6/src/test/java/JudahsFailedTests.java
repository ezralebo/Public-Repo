
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.DocumentStore;
import edu.yu.cs.com1320.project.stage6.DocumentStore.DocumentFormat;
import edu.yu.cs.com1320.project.stage6.impl.DocumentImpl;
import edu.yu.cs.com1320.project.stage6.impl.DocumentStoreImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;


class JudahsFailedTests {// want to fail

    @TempDir
    File baseDir;                 // JUnit auto-cleans this directory

    private DocumentStore store;
    private URI u1, u2, u3;

    /* ---------- helpers ---------- */
    private static ByteArrayInputStream txt(String s) {
        return new ByteArrayInputStream(s.getBytes());
    }

    @BeforeEach
    void init() throws Exception {
        store = new DocumentStoreImpl(baseDir);
        store.setMaxDocumentCount(2);  // limit of 2 triggers eviction quickly

        u1 = new URI("doc://1");
        u2 = new URI("doc://2");
        u3 = new URI("doc://3");
    }

    /* =====================================================================
     * 1) put() REPLACING a document that is currently on DISK
     * ===================================================================== */
    @Test
    void npeWhenReplacingDiskDocWithPut() throws Exception {
        store.put(txt("one"),   u1, DocumentFormat.TXT); // RAM 1
        store.put(txt("two"),   u2, DocumentFormat.TXT); // RAM 2 (limit hit)
        store.put(txt("three"), u3, DocumentFormat.TXT); // ➜ evicts u1 to disk

        // u1 is now on disk. Replacing it should create wrapper or null-check.
        assertThrows(NullPointerException.class, () ->
                        store.put(txt("one-NEW"), u1, DocumentFormat.TXT),
                "Replacing a disk-resident doc via put() still throws NPE");
    }

    /* =====================================================================
     * 2) Delete a RAM doc, then search so a DISK doc is re-loaded
     * ===================================================================== */
    @Test
    void npeWhenDiskDocReloadedViaSearchAfterDelete() throws Exception {
        store.put(txt("apple one"), u1, DocumentFormat.TXT); // RAM
        store.put(txt("two"),       u2, DocumentFormat.TXT); // RAM (limit hit)
        store.put(txt("three"),     u3, DocumentFormat.TXT); // ➜ evicts u1

        // Delete a RAM-resident document (u2)
        store.delete(u2);

        // Search keyword "apple" forces disked u1 back into RAM and updates heap
        assertThrows(NullPointerException.class, () ->
                        store.search("apple"),
                "Search that reloads a disk doc still throws NPE");
    }

    @Test
    void testEvictionAndRestore() throws IOException {
        URI uri1 = URI.create("doc://1");
        URI uri2 = URI.create("doc://2");
        URI uri3 = URI.create("doc://3");

        Document doc1 = new DocumentImpl(uri1, "hello world", null);
        Document doc2 = new DocumentImpl(uri2, "another test", null);
        Document doc3 = new DocumentImpl(uri3, "final doc", null);

        store.setMaxDocumentCount(2);
        store.put(new ByteArrayInputStream(doc1.getDocumentTxt().getBytes()), uri1, DocumentFormat.TXT);
        store.put(new ByteArrayInputStream(doc2.getDocumentTxt().getBytes()), uri2, DocumentFormat.TXT);

        // Both doc1 and doc2 should be in memory
        assertNotNull(store.get(uri1));
        assertNotNull(store.get(uri2));

        // Put a third document, triggering eviction
        store.put(new ByteArrayInputStream(doc3.getDocumentTxt().getBytes()), uri3, DocumentFormat.TXT);

        // Only two of the three should now be in memory

        // One of the earlier documents must have been evicted. Attempt to access it:
        Document restored = store.get(uri1); // Triggers rehydration if it was evicted

        assertNotNull(restored); // Should succeed without throwing
        assertEquals("hello world", restored.getDocumentTxt());

        // Now doc1 must be in memory again

    }


}
