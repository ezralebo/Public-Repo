package edu.yu.cs.com1320.project.stage6.impl;

import edu.yu.cs.com1320.project.stage6.Document;
import java.net.URI;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;


public class DocumentImpl implements Document  {
    private URI uri;
    private String txt;
    private byte[] binaryData;
    private HashMap<String, String> metaData;
    private Map<String, Integer> wordCounts;
    private long lastUseTime;


    public DocumentImpl(URI uri, String text, Map<String, Integer> wordCountMap){
        if (uri == null || uri.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("URI cannot be null or blank");
        }
        if(text == null){
            throw new IllegalArgumentException("Text cannot be null");
        }
        if(text.isEmpty()){
            throw new IllegalArgumentException("Text cannot be empty");
        }
        this.uri = uri;
        this.txt = text;
        if (wordCountMap == null){
            this.wordCounts = new HashMap<>();
            countWords(this.txt, this.wordCounts);
        }
        else{
            this.wordCounts = wordCountMap;
        }
        this.metaData = new HashMap<>();
        this.binaryData = null;//text doc doesn't have binaryData
        this.lastUseTime = System.nanoTime();
    }
    public DocumentImpl(URI uri, byte[] binaryData){
        if (uri == null || uri.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("URI cannot be null or blank");
        }
        if(binaryData == null){
            throw new IllegalArgumentException("Binary data cannot be null");
        }
        if(binaryData.length == 0){
            throw new IllegalArgumentException("Binary data cannot be empty");
        }
        this.wordCounts = new HashMap<>();
        this.uri = uri;
        this.txt = null; //binaryData doc doesn't have text
        this.metaData = new HashMap<>();
        this.binaryData = binaryData;
        this.lastUseTime = System.nanoTime();
    }

    public String setMetadataValue(String key, String value) {
        if (key == null) {
            throw new IllegalArgumentException("Key can't be null");
        }
        if (key.isBlank()) {
            throw new IllegalArgumentException("Key can't be blank");
        }
        return metaData.put(key, value);
    }

    public void setMetadata(HashMap<String, String> metadata){
        this.metaData = metadata;
    }

    public String getMetadataValue(String key) {
        if (key == null) {
            throw new IllegalArgumentException("Key can't be null");
        }
        if (key.isBlank()) {
            throw new IllegalArgumentException("Key can't be blank");
        }
        return metaData.get(key);
    }

    public HashMap<String, String> getMetadata(){
        HashMap<String, String> copy = new HashMap<>();
        for (String key : this.metaData.keySet()) { // Assuming metadata is a HashTableImpl<String, String>
            copy.put(key, this.metaData.get(key));  // Copying each key-value pair
        }
        return copy;
    }


    public String getDocumentTxt(){
        return this.txt;
    }

    public byte[] getDocumentBinaryData(){
        return this.binaryData;
    }

    public URI getKey(){
        return this.uri;
    }

    public int hashCode(){
        int result = uri.hashCode();
        result = 31 * result + (this.txt != null ? this.txt.hashCode() : 0);
        result = 31 * result + Arrays.hashCode(this.binaryData);
        return Math.abs(result);
    }

    public boolean equals(Object doc){
        if (this == doc){
            return true;
        }
        if(doc == null){
            return false;
        }
        if (!(doc instanceof DocumentImpl)){
            return false;
        }
        DocumentImpl other = ((DocumentImpl) doc);
        return (other.hashCode() == this.hashCode());
    }

    public int wordCount(String word){
        if (this.wordCounts.containsKey(word)){
            return this.wordCounts.get(word);
        }
        return 0;
    }

    public HashMap<String, Integer> getWordMap(){
        HashMap<String, Integer> copy = new HashMap<>();
        for (String key : this.wordCounts.keySet()) {
            copy.put(key, this.wordCounts.get(key));  // Copying each key-value pair
        }
        return copy;
    }

    public void setWordMap(HashMap<String, Integer> wordMap){
        this.wordCounts = wordMap;
    }

    private void countWords(String txt, Map<String, Integer> wordCounts) {
        String[] inputWords = txt.split(" ");
        for (String inputWord : inputWords) {
            inputWord = inputWord.trim().replaceAll("[^a-zA-Z0-9]", "");
            if (this.wordCounts.containsKey(inputWord)) {
                this.wordCounts.put(inputWord, this.wordCounts.get(inputWord) + 1);
            } else {
                this.wordCounts.put(inputWord, 1);
            }
        }
    }

    public Set<String> getWords(){
        return this.wordCounts.keySet();
    }

    public long getLastUseTime(){
        return lastUseTime;
    }
    public void setLastUseTime(long timeInNanoseconds) {
        this.lastUseTime = timeInNanoseconds;
    }

    @Override
    public int compareTo(Document other) {
        return Long.compare(this.lastUseTime, other.getLastUseTime());
    }
}
