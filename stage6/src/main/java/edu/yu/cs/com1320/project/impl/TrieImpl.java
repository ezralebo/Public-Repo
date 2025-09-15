
package edu.yu.cs.com1320.project.impl;

import edu.yu.cs.com1320.project.Trie;
import java.util.*;

public class TrieImpl<Value> implements Trie<Value> {

    private static final int alphabetSize = 128; // extended ASCII
    private Node<Value> root; // root of trie

    private static class Node<Value> {
        //Ayein if these should be protected or private with getters or what - and if the class should be public
        private Set<Value> valueCollection;
        protected Node[] links = new TrieImpl.Node[alphabetSize];

        public Set<Value> getValueCollection() {
            return valueCollection;
        }

        public void setValueCollection(Set<Value> valueCollection) {
            this.valueCollection = valueCollection;
        }

        public Node(){
            this.valueCollection = new HashSet<>();
            this.links = new TrieImpl.Node[alphabetSize];
        }
    }
    //general note- the stam set is to make sure no duplicates - turns to a list to sort it.
    public TrieImpl() {
        this.root = new Node<>();
    }

    public void put(String key, Value val) {
        if (key == null){
            throw new NullPointerException(("key can't be null"));
        }
        if(val == null){
            deleteAll(key);
        }
        else{
            this.root = put(this.root, key, val, 0);
        }
    }

    private Node put(Node x, String key, Value val, int d){
        if (key == null){
            throw new NullPointerException(("key can't be null"));
        }
        //if the link in the chain doesn't exist yet, create it
        if (x == null){
            x = new Node();
        }
        //if we reached the end of the word, this is the spot to set the value, and the method ends there.
        if (d == key.length())
        {
            x.getValueCollection().add(val);
            return x;
        }
        //proceed to the next node in the chain of nodes that
        //forms the desired key
        char c = key.charAt(d);
        x.links[c] = this.put(x.links[c], key, val, d + 1);
        return x;
    }

    public Set<Value> get(String key){
        if (key == null){
            throw new NullPointerException(("key can't be null"));
        }
        Node x = getNode(this.root, key, 0);
        if (x == null || x.getValueCollection().isEmpty()){
            return new HashSet<>();
        }
        else{
            Set<Value> results = new HashSet<>(x.getValueCollection());
            return results;
        }
    }

    public Set<Value> deleteAll(String key){
        if (key == null){
            throw new NullPointerException(("key can't be null"));
        }
        Set<Value> deletedStuff = new HashSet<Value>();
        this.root = deleteAll(this.root, key, 0, deletedStuff);
        return deletedStuff;
    }

    private Node deleteAll(Node x, String key, int d, Set<Value> deletedStuff){
        // this branch is if the thing to delete never actually existed
        if (x == null){
            return null;
        }
        if (key == null){
            throw new IllegalArgumentException("key cannot be null");
        }
        //value to delete was found
        if (d == key.length())
        {
            deletedStuff.addAll(x.getValueCollection());
            x.setValueCollection(new HashSet<>()); // Ensures it’s not null, just empty
        }
        //continue down the trie to the target node
        else
        {
            char c = key.charAt(d);
            x.links[c] = this.deleteAll(x.links[c], key, d + 1, deletedStuff);
        }
        //if no kids, null out link and delete it.
        if(x.getValueCollection() == null && allChildrenNull(x.links)){
            return null;
        }//if yes kids, just stay and chill *cool emoji*
        return x;
    }

    private boolean allChildrenNull(Node[] links) {
        for (Node link : links) {
            if (link != null) {
                return false;
            }
        }
        return true;
    }

    public List<Value> getSorted(String key, Comparator<Value> comparator){
        if (key == null){
            throw new NullPointerException(("key can't be null"));
        }
        Set<Value> results = new HashSet<>(get(key));
        if(results.isEmpty()){
            return new ArrayList<>();
        }
        else {
            List<Value> sorted = new ArrayList<>(results);
            sorted.sort(comparator);
            return sorted;
        }
    }
    // this method is mad hype - this will return the node we're searching for. It should save mad time. Just call on root with 0
    private Node getNode(Node x, String key, int d){
        if (x == null){
            return null;
        }
        if (d == key.length()){
            return x;
        }
        char c = key.charAt(d);
        return getNode(x.links[c], key, d+1);
    }

    public List<Value> getAllWithPrefixSorted(String prefix, Comparator<Value> comparator){
        if (prefix == null){
            throw new NullPointerException(("key can't be null"));
        }
        Node x = getNode(this.root, prefix, 0);
        if(x == null || x.getValueCollection() == null && allChildrenNull(x.links)){
            return new ArrayList<>();
        }
        else{
            Set<Value> results = new HashSet<>();
            collectAllValues(x, results);
            List<Value> sorted = new ArrayList<>(results);
            sorted.sort(comparator);
            return sorted;
        }
    }

    private void collectAllValues(Node x, Set<Value> results) {
        if (x == null) {
            return;
        }
        // Collect values from the current node
        if (x.getValueCollection() != null) {
            results.addAll(x.getValueCollection());
        }
        // Recursively collect values from all children
        for (Node child : x.links) {
            collectAllValues(child, results);
        }
    }

    public Value delete(String key, Value val){
        if (key == null){
            throw new NullPointerException(("key can't be null"));
        }
        if (val == null){
            return null;
        }
        Node x = this.getNode(this.root, key, 0);
        if (x==null){
            return null;
        }
        if(x.getValueCollection().remove(val)){
            if(x.getValueCollection().isEmpty() && allChildrenNull(x.links)) {
                this.root = cleanupAfterDelete(this.root, key, 0);
            }
            return val;
        }
        else{
            return null;
        }

    }
    // I really hope this works
    private Node cleanupAfterDelete(Node x, String key, int d) {
        if (x == null) {
            return null;
        }
        if (d < key.length()) {//this will go thru the keys and hit the bottom. As recursive methods hit, we'll make our way back up.
            char c = key.charAt(d);
            x.links[c] = cleanupAfterDelete(x.links[c], key, d + 1);//whatever this method ends up returning will be the new child of the one before it.
        }
        boolean hasValues = x.getValueCollection() != null && !x.getValueCollection().isEmpty(); //check if any values
        boolean hasChildren = !allChildrenNull(x.links);
        // If no values and no children, remove the node
        return (hasValues || hasChildren) ? x : null;
    }

    public Set<Value> deleteAllWithPrefix(String prefix) {
        if (prefix == null){
            throw new NullPointerException(("key can't be null"));
        }
        Set<Value> deletedValues = new HashSet<>();
        this.root = deleteAllWithPrefix(this.root, prefix, 0, deletedValues);
        return deletedValues;
    }

    private Node deleteAllWithPrefix(Node x, String prefix, int d, Set<Value> deletedValues) {
        if (x == null) {
            return null;
        }
        if (d == prefix.length()) {//save full subtree and delete it
            collectAllValues(x, deletedValues);
            return null;
        }
        // if not at prefix node yet
        char c = prefix.charAt(d);
        x.links[c] = deleteAllWithPrefix(x.links[c], prefix, d + 1, deletedValues);//when we hit length, it'll return null where the subtrie used to be rooted
        // After deleting, clean up this node if needed
        if (x.getValueCollection() == null || x.getValueCollection().isEmpty()) {
            if (allChildrenNull(x.links)) {
                return null; // Remove this node if no values & no children
            }
        }
        return x;
    }
}
