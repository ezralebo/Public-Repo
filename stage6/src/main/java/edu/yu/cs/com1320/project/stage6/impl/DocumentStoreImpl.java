package edu.yu.cs.com1320.project.stage6.impl;

import edu.yu.cs.com1320.project.MinHeap;
import edu.yu.cs.com1320.project.Stack;
import edu.yu.cs.com1320.project.Trie;
import edu.yu.cs.com1320.project.BTree;
import edu.yu.cs.com1320.project.impl.BTreeImpl;
import edu.yu.cs.com1320.project.impl.MinHeapImpl;
import edu.yu.cs.com1320.project.impl.StackImpl;
import edu.yu.cs.com1320.project.impl.TrieImpl;
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.DocumentStore;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.*;

import edu.yu.cs.com1320.project.undo.CommandSet;
import edu.yu.cs.com1320.project.undo.GenericCommand;
import edu.yu.cs.com1320.project.undo.Undoable;

public class DocumentStoreImpl implements DocumentStore {
    private BTree<URI, Document> beachRee;
    private Stack<Undoable> commandStack;
    private Trie<URI> trieYourBest;
    private MinHeap<UriAndTime> hoChiMinHeap;
    private int maxDocs;
    private int maxBytes;
    private boolean createUndo;
    private int currentDocCount;
    private int currentByteCount;
    private Map<URI, UriAndTime> inMemory;
    private Set<URI> allUris;


    private class UriAndTime implements Comparable<UriAndTime> {
        URI uri;
        long lastUseTime;

        UriAndTime(URI uri, long lastUseTime) {
            this.uri = uri;
            this.lastUseTime = lastUseTime;
        }

        public void setLastUseTime(long timeInNanoseconds) {
            this.lastUseTime = timeInNanoseconds;
        }

        @Override
        public int compareTo(UriAndTime other) {
            return Long.compare(this.lastUseTime, other.lastUseTime);
        }
        @Override
        public boolean equals(Object o) {
            return o instanceof UriAndTime && this.uri.equals(((UriAndTime)o).uri);
        }
        @Override
        public int hashCode() { return uri.hashCode(); }

    }

    public DocumentStoreImpl() {
        this.beachRee = new BTreeImpl<>();
        this.commandStack = new StackImpl<>();
        this.trieYourBest = new TrieImpl<>();
        this.hoChiMinHeap = new MinHeapImpl<>();
        this.maxDocs = Integer.MAX_VALUE;
        this.maxBytes = Integer.MAX_VALUE;
        this.createUndo = true;
        this.currentByteCount = 0;
        this.currentDocCount = 0;
        this.inMemory = new HashMap<>();
        this.beachRee.setPersistenceManager(new DocumentPersistenceManager(null));
        this.allUris = new HashSet<>();
    }

    public DocumentStoreImpl(File baseDir) {
        this.beachRee = new BTreeImpl<>();
        this.beachRee.setPersistenceManager(new DocumentPersistenceManager(baseDir));
        this.commandStack = new StackImpl<>();
        this.trieYourBest = new TrieImpl<>();
        this.hoChiMinHeap = new MinHeapImpl<>();
        this.maxDocs = Integer.MAX_VALUE;
        this.maxBytes = Integer.MAX_VALUE;
        this.createUndo = true;
        this.currentByteCount = 0;
        this.currentDocCount = 0;
        this.inMemory = new HashMap<>();
        this.allUris = new HashSet<>();
    }


    public String setMetadata(URI uri, String key, String value) {
        if (uri == null || uri.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("URI cannot be null or blank");
        }
        if (key == null) {
            throw new IllegalArgumentException("Key can't be null");
        }
        if (key.isBlank()) {
            throw new IllegalArgumentException("Key can't be blank");
        }
        Document doc = this.beachRee.get(uri);
        if (doc == null) {
            throw new IllegalArgumentException("No document stored at this uri");
        }
        String oldValue = doc.setMetadataValue(key, value);
        GenericCommand command = new GenericCommand(uri, (u) -> {
            if (oldValue == null) {
                doc.setMetadataValue(key, null);
                newOrOldDoc(uri, System.nanoTime(), doc);
            } else {
                doc.setMetadataValue(key, oldValue);
                newOrOldDoc(uri, System.nanoTime(), doc);
            }
        });
        commandStack.push(command);
        long now = System.nanoTime();
        newOrOldDoc(uri, now, doc);
        return oldValue;
    }

    private void newOrOldDoc(URI uri, long now, Document doc) {
        if (inMemory.containsKey(uri)) {//was already there
            setTimeAndReheapify(uri, now);
            doc.setLastUseTime(now);
        }
        else{//new doc brought in
            deserializeUpdate(uri, doc, now);
        }
    }

    private void setTimeAndReheapify(URI uri, long now) {
        UriAndTime oldTime = inMemory.get(uri);
        if (oldTime!=null) {
            oldTime.setLastUseTime(now);//change time
            this.hoChiMinHeap.reHeapify(oldTime);
        }
    }

    public String getMetadata(URI uri, String key) {
        if (uri == null || uri.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("URI cannot be null or blank");
        }
        if (key == null) {
            throw new IllegalArgumentException("Key can't be null");
        }
        if (key.isBlank()) {
            throw new IllegalArgumentException("Key can't be blank");
        }
        Document doc = this.beachRee.get(uri);
        if (doc == null) {
            throw new IllegalArgumentException("No document stored at this uri");
        }
        newOrOldDoc(uri, System.nanoTime(), doc);
        return doc.getMetadataValue(key);
    }

    public int put(InputStream input, URI uri, DocumentFormat format) throws IOException {
        throwErrorPut(uri, format);
        Document removedDoc = this.beachRee.get(uri);
        if (input == null) {this.delete(uri);
            return (removedDoc != null) ? removedDoc.hashCode() : 0; //if not null, return hashcode. If yes, return 0
        }
        this.allUris.add(uri);
        byte[] byteArray = input.readAllBytes();// Read InputStream into a byte array
        if (byteArray.length == 0) {throw new IllegalArgumentException("Input stream is empty");}
        Document newDoc;// Create a Document based on the format.This method is basically constructing a new document within the docstore
        if (format == DocumentFormat.TXT) {
            newDoc = new DocumentImpl(uri, new String(byteArray), null);//Convert bytes to string
            putNewWordsInTrie(newDoc);
        } else {newDoc = new DocumentImpl(uri, byteArray); }//Store bytes
        long time = System.nanoTime();
        Document oldDoc = beachRee.put(uri, newDoc);//this is actually the putting. We save the old doc so we can return its hashcode
        if (oldDoc!=null){//replacing
            if(inMemory.containsKey(uri)) {
                currentByteCount -= getDocSize(oldDoc);
                if (format == DocumentFormat.TXT) {
                    deleteWordsFromTrie(oldDoc);
                }
                setTimeAndReheapify(uri, time);
            }
            else{
                UriAndTime newInfo = new UriAndTime(uri, time);
                inMemory.put(uri, newInfo);
                this.hoChiMinHeap.insert(newInfo);
                currentDocCount++;
            }
        }else{//adding
            UriAndTime newInfo = new UriAndTime(uri, time);
            inMemory.put(uri, newInfo);
            this.hoChiMinHeap.insert(newInfo);
            currentDocCount++;}
        currentByteCount+=getDocSize(newDoc);
        enforceMemoryLimits();
        newDoc.setLastUseTime(time);
        commandStack.push(createUndoCommand(uri, oldDoc, newDoc, time));
        return (oldDoc != null) ? oldDoc.hashCode() : 0;
    }

    private void putNewWordsInTrie(Document newDoc) {
        for (String word : newDoc.getWords()) {
            this.trieYourBest.put(word, newDoc.getKey());
        }
    }

    private void deleteWordsFromTrie(Document oldDoc) {
        for (String word : oldDoc.getWords()) {
            this.trieYourBest.delete(word, oldDoc.getKey());
        }
    }

    public Document get(URI url) {
        if(url == null){
            throw new IllegalArgumentException("URI can't be null");
        }
        Document doc = this.beachRee.get(url); // or wherever the document is fetched from
        if (doc == null) {
            return null;
        }
        long now = System.nanoTime();
        doc.setLastUseTime(now);
        newOrOldDoc(url, now, doc);
        return doc;
    }

    private void deserializeUpdate(URI url, Document doc, long now) {
        this.currentDocCount++;
        this.currentByteCount += getDocSize(doc);
        UriAndTime newDoc= new UriAndTime(url, now);
        this.hoChiMinHeap.insert(newDoc);
        this.inMemory.put(url, newDoc);
        try {
            this.enforceMemoryLimits();
        } catch (IOException e) {
            throw new RuntimeException("couldn't serialize");
        }
        doc.setLastUseTime(now);
    }

    public boolean delete(URI url) {
        if (url == null) {
            throw new IllegalArgumentException("URI cannot be null");
        }
        Document removedDoc = this.get(url); // Delete from Btree 1
        if (removedDoc == null)
            return false;
        beachRee.put(url, null);
        UriAndTime removedHeap = this.inMemory.remove(url);//6
        this.inMemory.remove(url);
        this.allUris.remove(url);
        deleteWordsFromTrie(removedDoc);//2
        if(removedHeap!=null){
            removeFromMinHeap(removedHeap); //Remove from MinHeap without direct array access: 3
            this.currentByteCount -= getDocSize(removedDoc);//4
            this.currentDocCount--;//5
        }
        if (this.createUndo) {
            Undoable command = new GenericCommand<>(url, (u) -> {
                this.beachRee.put((URI) u, removedDoc); // Restore in btree
                putNewWordsInTrie(removedDoc);
                long now = System.nanoTime();
                removedDoc.setLastUseTime(now);
                if (removedHeap!=null){
                    removedHeap.setLastUseTime(now);
                    this.hoChiMinHeap.insert(removedHeap); // Restore in MinHeap
                    this.inMemory.put(url, removedHeap);
                }
                else{
                    UriAndTime newObj = new UriAndTime(url, now);
                    this.hoChiMinHeap.insert(newObj); // Restore in MinHeap
                    this.inMemory.put(url, newObj);
                }
                currentDocCount++;
                currentByteCount+=getDocSize(removedDoc);
                this.allUris.add(url);
                try {enforceMemoryLimits();}
                catch (IOException e) {throw new RuntimeException("couldn't serialize");}
            });
            commandStack.push(command);
        }
        return true;
    }

    private void removeFromMinHeap(UriAndTime docToRemove) {
        List<Comparable> tempHeap = new ArrayList<>();
        boolean found = false;
        while (this.hoChiMinHeap.peek() != null) { // Check if not empty using peek()
            Comparable current = this.hoChiMinHeap.remove();
            if (current != null && current.equals(docToRemove) && !found) {
                found = true;
                // Don't add it back to the temp list
            } else if (current != null) {
                tempHeap.add(current);
            }
        }
        // Re-insert all the elements we kept
        for (Comparable doc : tempHeap) {
            this.hoChiMinHeap.insert((UriAndTime) doc); // Needs cast back to uriandtime
        }
    }

    public void undo() throws IllegalStateException {
        if (commandStack.size() <= 0) {
            throw new IllegalStateException("Nothing to undo");
        }
        Undoable command = commandStack.pop();
        if (command instanceof CommandSet) {
            CommandSet undoing = (CommandSet) command;
            undoing.undoAll();
        }
        else {
            command.undo();
        }
    }

    public void undo(URI url) throws IllegalStateException {
        if (commandStack.size()<= 0) {
            throw new IllegalStateException("Nothing to undo");
        }
        Stack<Undoable> tempStack = new StackImpl<>();
        boolean found = processUndoForURI(url, tempStack);
        restoreRemainingCommands(tempStack);
        if (!found) {
            throw new IllegalStateException("No action found for the given document");
        }
    }

    public List<Document> search(String keyword) {
        if (keyword == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        Comparator<URI> wordFrequencyComparator = (d1, d2) ->
                Integer.compare(beachRee.get(d2).wordCount(keyword), beachRee.get(d1).wordCount(keyword));//I think this just needs tobe chnaged with a btree get
        List<URI> matches = this.trieYourBest.getSorted(keyword, wordFrequencyComparator);
        List<Document> searchResults = new ArrayList<>();
        long now =System.nanoTime();
        for (URI uri : matches){
            Document doc = beachRee.get(uri); // is it okay that this kinda ruins the memory stuff?
            searchResults.add(doc);
            doc.setLastUseTime(now);
            if (inMemory.containsKey(uri)){//FIX 1!!!!!!!!!!!!
                setTimeAndReheapify(uri, now);
            }
            else{
                UriAndTime addToHeap = new UriAndTime(uri, now);
                hoChiMinHeap.insert(addToHeap);
                inMemory.put(uri, addToHeap);
                currentDocCount++;
                currentByteCount+=getDocSize(doc);
            }
            try {
                enforceMemoryLimits();
            } catch (IOException e) {
                throw new RuntimeException("couldn't serialize");
            }
        }
        Comparator<Document> docFrequencyComparator = (d1, d2) ->
                Integer.compare(d2.wordCount(keyword), d1.wordCount(keyword));
        searchResults.sort(docFrequencyComparator);
        return searchResults;
    }

    public List<Document> searchByPrefix(String keywordPrefix) {
        if (keywordPrefix == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        Comparator<URI> wordFrequencyComparator = (d1, d2) ->
                Integer.compare(beachRee.get(d2).wordCount(keywordPrefix), beachRee.get(d1).wordCount(keywordPrefix));
        List<URI> matches = this.trieYourBest.getAllWithPrefixSorted(keywordPrefix, wordFrequencyComparator);
        List<Document> searchResults = new ArrayList<>();
        long now =System.nanoTime();
        for (URI uri : matches){
            Document doc = beachRee.get(uri); // is it okay that this kinda ruins the memory stuff?
            searchResults.add(doc);
            doc.setLastUseTime(now);
            if (inMemory.containsKey(uri)){//FIX 1!!!!!!!!!!!!
                setTimeAndReheapify(uri, now);
            }
            else{
                UriAndTime addToHeap = new UriAndTime(uri, now);
                hoChiMinHeap.insert(addToHeap);
                inMemory.put(uri, addToHeap);
                currentByteCount+=getDocSize(doc);
                currentDocCount++;
            }
            try {
                enforceMemoryLimits();
            } catch (IOException e) {
                throw new RuntimeException("couldn't serialize");
            }
        }
        Comparator<Document> docFrequencyComparator = (d1, d2) ->
                Integer.compare(d2.wordCount(keywordPrefix), d1.wordCount(keywordPrefix));
        searchResults.sort(docFrequencyComparator);
        return searchResults;
    }

    public Set<URI> deleteAll(String keyword) {
        if (keyword == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        Set<URI> matches = this.trieYourBest.deleteAll(keyword);
        CommandSet<URI> commandSet = new CommandSet<>();
        for (URI uri : matches) {//for every doc w keyword
            Document doc = beachRee.get(uri);
            this.deleteAllReferences(doc);
            commandSet.addCommand(new GenericCommand<>(doc.getKey(), (target) -> {
                undoGroupDelete(doc, target);
            }));
        }
        if (!commandSet.isEmpty()) {
            this.commandStack.push(commandSet);
        }
        return matches;
    }

    public Set<URI> deleteAllWithPrefix(String keywordPrefix) {
        if (keywordPrefix == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        Set<URI> matches = this.trieYourBest.deleteAllWithPrefix(keywordPrefix);
        CommandSet<URI> commandSet = new CommandSet<>();
        for (URI uri : matches) {//for every doc w keyword
            Document doc = beachRee.get(uri);
            this.deleteAllReferences(doc);
            commandSet.addCommand(new GenericCommand<>(doc.getKey(), (target) -> {
                undoGroupDelete(doc, target);
            }));
        }
        if (!commandSet.isEmpty()) {
            this.commandStack.push(commandSet);
        }
        return matches;
    }

    public List<Document> searchByMetadata(Map<String,String> keysValues) {
        if (keysValues == null) throw new IllegalArgumentException("keysValues cannot be null");
        List<Document> results = new ArrayList<>();
        long now = System.nanoTime();
        for (URI uri : this.allUris) {
            boolean wasInMemory = inMemory.containsKey(uri); // snapshot
            Document doc = this.beachRee.get(uri);
            if (doc == null) continue;
            boolean matchesAll = true;
            for (var entry : keysValues.entrySet()) {
                String val = doc.getMetadataValue(entry.getKey());
                if (val == null || !val.equals(entry.getValue())) {
                    matchesAll = false;
                    break;
                }
            }
            if (matchesAll) {
                doc.setLastUseTime(now);
                if (wasInMemory) {
                    setTimeAndReheapify(uri, now);
                } else {deserializeUpdate(uri, doc, now);}
                results.add(doc);
            } else {
                if (!wasInMemory) {
                    try {this.beachRee.moveToDisk(uri);
                    } catch (IOException e) {throw new RuntimeException("couldn't serialize");}
                }
            }
        }
        return results;
    }

    public List<Document> searchByKeywordAndMetadata(String keyword, Map<String,String> keysValues) {
        if (keyword == null || keysValues == null)
            throw new IllegalArgumentException("arguments cannot be null");
        Comparator<URI> freqCmp = (u1, u2) ->
                Integer.compare(beachRee.get(u2).wordCount(keyword),
                        beachRee.get(u1).wordCount(keyword));
        List<URI> keywordHits = trieYourBest.getSorted(keyword, freqCmp);
        return filterByMetadataWithMemoryHandling(keywordHits, keysValues, keyword);
    }

    public List<Document> searchByPrefixAndMetadata(String keywordPrefix,
                                                    Map<String,String> keysValues) {
        if (keywordPrefix == null || keysValues == null)
            throw new IllegalArgumentException("arguments cannot be null");

        Comparator<URI> freqCmp = (u1, u2) ->
                Integer.compare(beachRee.get(u2).wordCount(keywordPrefix),
                        beachRee.get(u1).wordCount(keywordPrefix));
        List<URI> prefixHits = trieYourBest.getAllWithPrefixSorted(keywordPrefix, freqCmp);
        return filterByMetadataWithMemoryHandling(prefixHits, keysValues, keywordPrefix);
    }


    private List<Document> filterByMetadataWithMemoryHandling(List<URI> candidates, Map<String,String> keysValues, String keyword) {
        List<Document> results = new ArrayList<>();
        long now = System.nanoTime();
        for (URI uri : candidates) {
            boolean wasInMemory = inMemory.containsKey(uri);
            Document doc = beachRee.get(uri);
            if (doc == null) continue;
            boolean matchesAll = true;
            for (var e : keysValues.entrySet()) {
                String actual = doc.getMetadataValue(e.getKey());
                if (actual == null || !actual.equals(e.getValue())) {
                    matchesAll = false;
                    break;
                }
            }
            if (matchesAll) {
                doc.setLastUseTime(now);
                if (wasInMemory) {setTimeAndReheapify(uri, now);
                } else {
                    deserializeUpdate(uri, doc, now);
                }
                results.add(doc);
            } else {
                if (!wasInMemory) {
                    try {beachRee.moveToDisk(uri);}
                    catch (IOException ioe) {throw new RuntimeException("couldn't serialize"); }
                }
            }
        }
        Comparator<Document> docFrequencyComparator = (d1, d2) ->
                Integer.compare(d2.wordCount(keyword), d1.wordCount(keyword));
        results.sort(docFrequencyComparator);
        return results;
    }

    public Set<URI> deleteAllWithMetadata(Map<String,String> keysValues){
        if (keysValues == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        List<Document> toDelete = searchByMetadata(keysValues);
        Set<URI> deletedURIs = new HashSet<>();
        CommandSet<URI> commandSet = new CommandSet<>();
        for (Document doc : toDelete) {//for every doc w metadata
            URI uri = doc.getKey();
            deletedURIs.add(uri);
            deleteAllReferences(doc);
            commandSet.addCommand(new GenericCommand<>(doc.getKey(), (target) -> {
                undoGroupDelete(doc, target);
            }));
        }
        if (!commandSet.isEmpty()) {
            this.commandStack.push(commandSet);
        }
        return deletedURIs;
    }

    public Set<URI> deleteAllWithKeywordAndMetadata(String keyword,Map<String,String> keysValues){
        if (keyword == null || keysValues == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        List<Document> toDelete = searchByKeywordAndMetadata(keyword, keysValues);
        Set<URI> deletedURIs = new HashSet<>();
        CommandSet<URI> commandSet = new CommandSet<>();
        for (Document doc : toDelete) {//for every doc w metadata
            URI uri = doc.getKey();
            deletedURIs.add(uri);
            deleteAllReferences(doc);
            commandSet.addCommand(new GenericCommand<>(doc.getKey(), (target) -> {
                undoGroupDelete(doc, target);
            }));
        }
        if (!commandSet.isEmpty()) {
            this.commandStack.push(commandSet);
        }
        return deletedURIs;
    }

    public Set<URI> deleteAllWithPrefixAndMetadata(String keywordPrefix, Map<String,String> keysValues){
        if (keywordPrefix == null || keysValues == null){
            throw new IllegalArgumentException(("nothing can be null"));
        }
        List<Document> toDelete = searchByPrefixAndMetadata(keywordPrefix, keysValues);
        Set<URI> deletedURIs = new HashSet<>();
        CommandSet<URI> commandSet = new CommandSet<>();
        for (Document doc : toDelete) {//for every doc w metadata
            URI uri = doc.getKey();
            deletedURIs.add(uri);
            deleteAllReferences(doc);
            commandSet.addCommand(new GenericCommand<>(doc.getKey(), (target) -> {
                undoGroupDelete(doc, target);
            }));
        }
        if (!commandSet.isEmpty()) {
            this.commandStack.push(commandSet);
        }
        return deletedURIs;
    }

    public void setMaxDocumentCount(int limit) {
        if (limit < 1){
            throw new IllegalArgumentException("Limit must be > 0");
        }
        this.maxDocs = limit;
        try {
            enforceMemoryLimits();
        } catch (IOException e) {
            throw new RuntimeException("couldn't serialize");
        }
    }

    public void setMaxDocumentBytes(int limit){
        if (limit < 1){
            throw new IllegalArgumentException("Limit must be > 0");
        }
        this.maxBytes = limit;
        try {
            enforceMemoryLimits();
        } catch (IOException e) {
            throw new RuntimeException("couldn't serialize");
        }
    }

    private void undoGroupDelete(Document doc, URI target) {
        this.beachRee.put(target, doc); //put doc back in btree 1
        putNewWordsInTrie(doc);//2
        long now = System.nanoTime();
        doc.setLastUseTime(now);
        UriAndTime putBack = new UriAndTime(target, now);
        inMemory.put(target, putBack);//3
        hoChiMinHeap.insert(putBack);//4
        this.currentDocCount++;//6
        this.currentByteCount+=getDocSize(doc);//5
        this.allUris.add(target);
        try {
            enforceMemoryLimits();
        } catch (IOException e) {
            throw new RuntimeException("couldn't serialize");
        }
    }

    private void deleteAllReferences(Document doc){
        URI uri = doc.getKey();
        this.createUndo = false;
        this.delete(uri);//Delete from HashTable and Trie. No undos created, no timestamp change
        this.createUndo = true;
    }

    private Undoable createUndoCommand(URI uri, Document oldDoc, Document newDoc, long time) {
        Undoable command = new GenericCommand<>(uri, (u) -> {
            this.currentByteCount-=getDocSize(newDoc);//6
            if (oldDoc == null) {
                UriAndTime uriTime = inMemory.remove(uri); //1
                this.beachRee.put(uri, null);//2
                removeFromMinHeap(uriTime);//3
                if (newDoc.getDocumentTxt() != null) {deleteWordsFromTrie(newDoc);}//4
                this.currentDocCount--;//5
            } else {
                long now = System.nanoTime();
                if (inMemory.containsKey(uri)){//FIX 1!!!!!!!!!!!!
                    setTimeAndReheapify(uri, now);
                }
                else{
                    UriAndTime addToHeap = new UriAndTime(uri, now);
                    hoChiMinHeap.insert(addToHeap);
                    inMemory.put(uri, addToHeap);
                }
                if (newDoc.getDocumentTxt() != null) {
                    deleteWordsFromTrie(newDoc);//3
                }
                this.beachRee.put(uri, oldDoc);//4
                oldDoc.setLastUseTime(now);
                if (oldDoc.getDocumentTxt() != null) {
                    putNewWordsInTrie(oldDoc);
                }
                this.currentByteCount+=getDocSize(oldDoc);//5, no 6
                try {
                    enforceMemoryLimits();
                } catch (IOException e) {
                    throw new RuntimeException("couldn't serialize");
                }
            }
        });
        return command;
    }


    private void throwErrorPut(URI uri, DocumentFormat format) {
        if (uri == null || uri.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("URI cannot be null or empty");
        }
        if (format == null) {
            throw new IllegalArgumentException("Format cannot be null");
        }
    }

    private boolean processUndoForURI(URI url, Stack<Undoable> tempStack) {
        while (commandStack.size() > 0) {
            Undoable command = commandStack.pop();
            if (isMatchingGenericCommand(command, url)) {
                ((GenericCommand<URI>) command).undo();
                return true;
            }
            if (isMatchingCommandSet(command, url, tempStack)) {
                return true;
            }
            tempStack.push(command);
        }
        return false;
    }

    private boolean isMatchingGenericCommand(Undoable command, URI url) {
        return command instanceof GenericCommand && ((GenericCommand<URI>) command).getTarget().equals(url);
    }

    private boolean isMatchingCommandSet(Undoable command, URI url, Stack<Undoable> tempStack) {
        if (command instanceof CommandSet) {
            CommandSet<URI> commandSet = (CommandSet<URI>) command;
            if (commandSet.containsTarget(url)) {
                commandSet.undo(url);
                if (!commandSet.isEmpty()) {
                    tempStack.push(commandSet);
                }
                return true;
            }
        }
        return false;
    }

    private void restoreRemainingCommands(Stack<Undoable> tempStack) {
        while (tempStack.size() > 0) {
            commandStack.push(tempStack.pop());
        }
    }

    private void enforceMemoryLimits() throws IOException {
        while (this.currentDocCount > this.maxDocs || this.currentByteCount > this.maxBytes) {//need to remove from all things tracking current memory
            UriAndTime willDelete = this.hoChiMinHeap.remove();//deletes from heap - 1
            URI deletingUri = willDelete.uri;
            Document docToEvict = this.beachRee.get(deletingUri);
            if (docToEvict == null) {    // already on disk – just drop its wrapper
                inMemory.remove(deletingUri);
                continue;
            }
            if (docToEvict != null) {
                this.currentDocCount--; //deletes from doc number 2
                this.currentByteCount -= getDocSize(docToEvict); //deletes from byte count 3
                this.inMemory.remove(deletingUri); //deletes from map of uris in memory 4
                this.beachRee.moveToDisk(deletingUri);//deletes from btree 5
            }
        }
    }

    private int getDocSize(Document doc) {
        if (doc.getDocumentTxt() != null) {
            return doc.getDocumentTxt().getBytes().length;
        } else {
            return doc.getDocumentBinaryData().length;
        }
    }
}