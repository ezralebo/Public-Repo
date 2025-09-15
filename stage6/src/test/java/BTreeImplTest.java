import edu.yu.cs.com1320.project.impl.BTreeImpl;
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.PersistenceManager;
import edu.yu.cs.com1320.project.stage6.impl.DocumentImpl;
import edu.yu.cs.com1320.project.stage6.impl.DocumentPersistenceManager;
import org.junit.jupiter.api.*;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

public class BTreeImplTest {

    private BTreeImpl<URI, Document> btree;
    private PersistenceManager<URI, Document> pm;

    private Document doc1, doc2, doc3;
    private URI uri1, uri2, uri3;

    @BeforeEach
    public void setUp() throws Exception {
        btree = new BTreeImpl<>();
        File baseDir = new File(System.getProperty("java.io.tmpdir"), "btreeTest");
        baseDir.mkdirs();
        pm = new DocumentPersistenceManager(baseDir);
        btree.setPersistenceManager(pm);

        uri1 = new URI("http://example.com/doc1");
        uri2 = new URI("http://example.com/doc2");
        uri3 = new URI("http://example.com/doc3");

        doc1 = new DocumentImpl(uri1, "Hello World", null);
        doc2 = new DocumentImpl(uri2, "Another document", null);
        doc3 = new DocumentImpl(uri3, "Final doc", null);
    }

    @AfterEach
    public void tearDown() {
        File baseDir = new File(System.getProperty("java.io.tmpdir"), "btreeTest");
        deleteDir(baseDir);
    }

    private void deleteDir(File file) {
        if (file.isDirectory()) {
            for (File f : file.listFiles()) {
                deleteDir(f);
            }
        }
        file.delete();
    }

    @Test
    public void testPutAndGet() {
        assertNull(btree.put(uri1, doc1));
        assertEquals(doc1, btree.get(uri1));
    }

    @Test
    public void testPutOverwrite() {
        btree.put(uri1, doc1);
        Document newDoc = new DocumentImpl(uri1, "New content", new HashMap<>());
        assertEquals(doc1, btree.put(uri1, newDoc));
        assertEquals("New content", btree.get(uri1).getDocumentTxt());
    }

    @Test
    public void testMoveToDiskAndDeserialize() throws IOException {
        btree.put(uri2, doc2);
        btree.moveToDisk(uri2);
        // In-memory should be null, so get should trigger deserialization
        Document loadedDoc = btree.get(uri2);
        assertNotNull(loadedDoc);
        assertEquals(doc2.getDocumentTxt(), loadedDoc.getDocumentTxt());
    }

    @Test
    public void testMoveToDiskAndGetAfterDeleteFile() throws IOException {
        btree.put(uri3, doc3);
        btree.moveToDisk(uri3);
        File file = new File(System.getProperty("java.io.tmpdir") + "/btreeTest/example.com/doc3.json");
        assertTrue(file.exists());
        assertNotNull(btree.get(uri3));
    }

    @Test
    public void testMultipleInsertAndRetrieve() {
        btree.put(uri1, doc1);
        btree.put(uri2, doc2);
        btree.put(uri3, doc3);

        assertEquals(doc1, btree.get(uri1));
        assertEquals(doc2, btree.get(uri2));
        assertEquals(doc3, btree.get(uri3));
    }

    @Test
    public void testNullKey() {
        assertThrows(IllegalArgumentException.class, () -> btree.put(null, doc1));
        assertThrows(IllegalArgumentException.class, () -> btree.get(null));
    }

    @Test
    public void testPutNullValue() {
        btree.put(uri1, doc1);
        Document old = btree.put(uri1, null);
        assertEquals(doc1, old);
        assertNull(btree.get(uri1));
    }

}
