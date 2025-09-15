package edu.yu.cs.com1320.project.impl;

import edu.yu.cs.com1320.project.MinHeap;

import java.util.Arrays;
import java.util.NoSuchElementException;

public class MinHeapImpl<E extends Comparable<E>> extends MinHeap<E> {
    public MinHeapImpl(){
        this.elements = (E[]) new Comparable[11]; //Chat says this will work *shrugging emoji*
    }

    @Override
    public void reHeapify(E element) {
        if (element == null){
            return;
        }
        int j = getArrayIndex(element);
        if (j == -1) {
            return;
        }
        upHeap(j);
        downHeap(j);
    }

    @Override
    protected int getArrayIndex(E element) {
        if (element == null){
            return -1;
        }
        for (int i = 1; i <= this.count; i++){
            if (this.elements[i].equals(element)){
                return i;
            }
        }
        throw new NoSuchElementException("Element is not in heap");
    }

    @Override
    protected void doubleArraySize() {
        this.elements = Arrays.copyOf(this.elements, this.elements.length*2);
    }
}
