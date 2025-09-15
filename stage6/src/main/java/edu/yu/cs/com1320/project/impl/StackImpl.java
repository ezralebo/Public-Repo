package edu.yu.cs.com1320.project.impl;
import edu.yu.cs.com1320.project.Stack;

public class StackImpl<T> implements Stack<T> {

    private T[] data;
    private int top;

    public StackImpl(){
        this.data = (T[]) new Object[10]; //need to write it like this bc apparently java won't allow T Stam
        this.top = -1;
    }
    public void push(T element) {
        if(element == null){
            return;
        }
        if (top == this.data.length - 1) {
            doubleArray();
        }
        top++;
        data[top] = element;
        return;
    }

    public T pop() {
        if (top == -1) {
            return null;
        }
        T item = data[top];
        data[top] = null;
        top--;
        return item;
    }

    public T peek() {
        if (top == -1) {
            return null;
        }
        return data[top];
    }

    public int size(){
        return this.top + 1;
    }

    private void doubleArray(){
        T[] ogData = this.data;
        this.data = (T[]) new Object[ogData.length * 2];
        System.arraycopy(ogData, 0, this.data, 0, ogData.length); //numbers are position in copying from to start from  and copying to to start at
    }
}
