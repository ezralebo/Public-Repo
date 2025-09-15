
import edu.yu.cs.com1320.project.stage6.DocumentStore;
import edu.yu.cs.com1320.project.stage6.DocumentStore.DocumentFormat;
import edu.yu.cs.com1320.project.stage6.impl.DocumentStoreImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UndoBehaviorTest {

    @TempDir
    File tempDir;

    private DocumentStore store;
    private URI u1, u2, u3;

    private static InputStream txt(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    @BeforeEach
    void init() throws Exception {
        store = new DocumentStoreImpl(tempDir);
        u1 = URI.create("http://doc/1");
        u2 = URI.create("http://doc/2");
        u3 = URI.create("http://doc/3");

        store.put(txt("one"),   u1, DocumentFormat.TXT);
        store.put(txt("two"),   u2, DocumentFormat.TXT);
        store.put(txt("three"), u3, DocumentFormat.TXT);
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoPutNewDocRemovesIt() throws Exception {
        URI u4 = URI.create("http://doc/4");
        store.put(txt("four"), u4, DocumentFormat.TXT);

        assertEquals("four", store.get(u4).getDocumentTxt());

        store.undo();                       // global undo
        assertNull(store.get(u4));          // doc removed
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoPutReplacementRestoresOldVersion() throws Exception {
        store.put(txt("two-updated"), u2, DocumentFormat.TXT); // replace

        assertEquals("two-updated", store.get(u2).getDocumentTxt());

        store.undo(u2);                     // URI-specific
        assertEquals("two", store.get(u2).getDocumentTxt());
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoDeleteRestoresDoc() throws IOException {
        store.delete(u1);
        assertNull(store.get(u1));

        store.undo(u1);
        assertEquals("one", store.get(u1).getDocumentTxt());
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoSetMetadataReverts() throws IOException {
        store.setMetadata(u1, "author", "alice");
        assertEquals("alice", store.getMetadata(u1, "author"));

        store.undo();                       // global undo
        assertNull(store.getMetadata(u1, "author"));
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoDeleteAllKeywordRestoresAll() throws IOException {
        store.deleteAll("two");             // removes only doc2
        assertNull(store.get(u2));

        store.undo();                       // global CommandSet undo
        assertEquals("two", store.get(u2).getDocumentTxt());
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoDeleteAllKeywordUriSpecific() throws IOException {
        store.deleteAll("two");             // removes only doc2
        store.undo(u2);                     // URI-specific undo
        assertEquals("two", store.get(u2).getDocumentTxt());
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoDeleteAllWithPrefixRestores() throws IOException {
        store.deleteAllWithPrefix("th");    // deletes doc3
        assertNull(store.get(u3));

        store.undo();                       // global undo
        assertEquals("three", store.get(u3).getDocumentTxt());
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoDeleteAllWithMetadataRestores() throws IOException {
        store.setMetadata(u1, "tag", "x");
        store.setMetadata(u2, "tag", "x");

        store.deleteAllWithMetadata(Map.of("tag","x"));
        assertNull(store.get(u1));
        assertNull(store.get(u2));

        store.undo();                       // restore both
        assertEquals("one", store.get(u1).getDocumentTxt());
        assertEquals("two", store.get(u2).getDocumentTxt());
        assertEquals("x",   store.getMetadata(u2,"tag"));
    }

    /* ------------------------------------------------------------- */
    @Test
    void undoDeleteAllWithKeywordAndMetadataUriSpecific() throws IOException {
        store.setMetadata(u1, "cat", "y");
        store.setMetadata(u2, "cat", "y");
        store.deleteAllWithKeywordAndMetadata("one", Map.of("cat","y")); // deletes doc1 only

        assertNull(store.get(u1));
        assertNotNull(store.get(u2));

        store.undo(u1);                     // restore just u1
        assertEquals("one", store.get(u1).getDocumentTxt());
        assertEquals("y",   store.getMetadata(u1,"cat"));
        assertNotNull(store.get(u2));       // untouched
    }
}
