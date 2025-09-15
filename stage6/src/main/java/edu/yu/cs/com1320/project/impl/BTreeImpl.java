package edu.yu.cs.com1320.project.impl;

import edu.yu.cs.com1320.project.BTree;
import edu.yu.cs.com1320.project.stage6.PersistenceManager;

import java.io.IOException;
import java.util.Arrays;

public class BTreeImpl<Key extends Comparable<Key>, Value> implements BTree<Key, Value>{
    //max children per B-tree node = MAX-1 (must be an even number and greater than 2)
    private static final int MAX = 6;
    private BTreeImpl.Node root; //root of the B-tree
    private int height; //height of the B-tree
    private int n; //number of key-value pairs in the B-tree
    private PersistenceManager persyJackson;

    private static final class Node {
        private int entryCount; // number of entries
        private BTreeImpl.Entry[] entries = new BTreeImpl.Entry[BTreeImpl.MAX]; // the array of children
        private BTreeImpl.Node next;
        private BTreeImpl.Node previous;

        // create a node with k entries
        private Node(int k)
        {
            this.entryCount = k;
        }

        private void setNext(BTreeImpl.Node next)
        {
            this.next = next;
        }
        private BTreeImpl.Node getNext()
        {
            return this.next;
        }
        private void setPrevious(BTreeImpl.Node previous)
        {
            this.previous = previous;
        }
        private BTreeImpl.Node getPrevious()
        {
            return this.previous;
        }

        private BTreeImpl.Entry[] getEntries()
        {
            return Arrays.copyOf(this.entries, this.entryCount);
        }

    }

    //internal nodes: only use key and child
    //external nodes: only use key and value
    private static class Entry
    {
        private Comparable key;
        private Object val;
        private Node child;

        public Entry(Comparable key, Object val, Node child)
        {
            this.key = key;
            this.val = val;
            this.child = child;
        }
        public Object getValue()
        {
            return this.val;
        }
        public Comparable getKey()
        {
            return this.key;
        }
    }

    public BTreeImpl()
    {
        this.root = new Node(0);
    }



    public Value get(Key k) {
        if (k == null)
        {
            throw new IllegalArgumentException("argument to get() is null");
        }
        BTreeImpl.Entry entry = this.get(this.root, k, this.height);
        if(entry != null) {
            if(entry.getValue() != null){
                return (Value) entry.getValue();
            }
            else {
                Value v = (Value) tryToDeserialize(k);
                if (v != null){
                    this.put(k, v);
                }
                return v;
            }
        }
        return null;
    }

    private BTreeImpl.Entry get(BTreeImpl.Node currentNode, Key key, int height) {
        BTreeImpl.Entry[] entries = currentNode.entries;
        if (height == 0){//current node is external (i.e. height == 0)
            for (int j = 0; j < currentNode.entryCount; j++) {
                if(isEqual(key, entries[j].key)) {//found desired key. Return its value
                    return entries[j];
                }
            }
            return null;
        }
        else {//current node is internal (height > 0)
            for (int j = 0; j < currentNode.entryCount; j++) {
                //if (we are at the last key in this node OR the key we are looking for is less than the next key, i.e. the desired key must be in the subtree below the current entry), then recurse into the current entry’s child
                if (j + 1 == currentNode.entryCount || less(key, entries[j + 1].key)) {
                    return this.get(entries[j].child, key, height - 1);
                }
            }
            //didn't find the key
            return null;
        }
    }

    private Object tryToDeserialize(Key key) {
        if (this.persyJackson == null) return null;
        try {
            return this.persyJackson.deserialize(key);
        } catch (IOException e) {
            return null;
        }
    }

    private boolean less(Comparable k1, Comparable k2) {
        return k1.compareTo(k2) < 0;
    }

    private boolean isEqual(Comparable k1, Comparable k2) {
        return k1.compareTo(k2) == 0;
    }


    public Value put(Key k, Value v) {
        if (k == null) {
            throw new IllegalArgumentException("argument key to put() is null");
        }
        //if the key already exists in the b-tree, simply replace the value
        BTreeImpl.Entry alreadyThere = this.get(this.root, k, this.height);
        if(alreadyThere != null) {
            Value previousVal = (Value) alreadyThere.val;
            try {
                this.persyJackson.delete(k);
            } catch (IOException e) {
                throw new RuntimeException("delete failed");
            }
            alreadyThere.val = v;
            return previousVal;
        }
        BTreeImpl.Node newNode = this.put(this.root, k, v, this.height);
        this.n++;
        if (newNode == null) {
            return null;
        }
        //split the root:
        //Create a new node to be the root.
        //Set the old root to be new root's first entry.
        //Set the node returned from the call to put to be new root's second entry
        BTreeImpl.Node newRoot = new BTreeImpl.Node(2);
        newRoot.entries[0] = new BTreeImpl.Entry(this.root.entries[0].key, null, this.root);
        newRoot.entries[1] = new BTreeImpl.Entry(newNode.entries[0].key, null, newNode);
        this.root = newRoot;
        this.height++;
        return null;
    }

    private BTreeImpl.Node put(BTreeImpl.Node currentNode, Key key, Value val, int height) {
        int j;
        BTreeImpl.Entry newEntry = new BTreeImpl.Entry(key, val, null);
        if (height == 0) {        //external node
            for (j = 0; j < currentNode.entryCount; j++) {
                if (less(key, currentNode.entries[j].key)) {
                    break;
                }
            }
        }
        else {        // internal node
            for (j = 0; j < currentNode.entryCount; j++) {
                if ((j + 1 == currentNode.entryCount) || less(key, currentNode.entries[j + 1].key)) {
                    BTreeImpl.Node newNode = this.put(currentNode.entries[j++].child, key, val, height - 1);
                    if (newNode == null) {
                        return null;
                    }
                    newEntry.key = newNode.entries[0].key;
                    newEntry.val = null;
                    newEntry.child = newNode;
                    break;
                }
            }
        }
        for (int i = currentNode.entryCount; i > j; i--) {currentNode.entries[i] = currentNode.entries[i - 1];}
        currentNode.entries[j] = newEntry;
        currentNode.entryCount++;
        if (currentNode.entryCount < BTreeImpl.MAX) {return null;}
        else {return this.split(currentNode, height);}
    }

    private BTreeImpl.Node split(BTreeImpl.Node currentNode, int height) {
        BTreeImpl.Node newNode = new BTreeImpl.Node(BTreeImpl.MAX / 2);
        //by changing currentNode.entryCount, we will treat any value
        //at index higher than the new currentNode.entryCount as if
        //it doesn't exist

        currentNode.entryCount=(BTreeImpl.MAX/2);

        //copy top half of h into t
        for (int j = 0; j < BTreeImpl.MAX / 2; j++) {
            newNode.entries[j] = currentNode.entries[BTreeImpl.MAX / 2 + j];
        }
        for (int j = BTreeImpl.MAX / 2; j < BTreeImpl.MAX; j++) {
            currentNode.entries[j] = null;
        }
        //external node
        if (height == 0)
        {
            newNode.setNext(currentNode.getNext());
            newNode.setPrevious(currentNode);
            currentNode.setNext(newNode);
        }
        return newNode;
    }

    public void moveToDisk(Key k) throws IOException {
        if (k == null) throw new IllegalArgumentException("Key cannot be null");
        Entry x = get(this.root, k, this.height);
        if(this.persyJackson==null){
            throw new IllegalStateException("pm was not set");
        }
        this.persyJackson.serialize(k, x.val);
        x.val = null; // remove from memory
    }

    public void setPersistenceManager(PersistenceManager pm) {
        this.persyJackson = pm;
    }
}
