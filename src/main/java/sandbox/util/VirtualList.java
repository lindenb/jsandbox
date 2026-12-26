package sandbox.util;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class VirtualList<T> extends AbstractList<T> {
	final Supplier<Iterator<T>> iteratorSource;
	final Consumer<Iterator<T>> closer;
	private int buffer_index=-1;
	final List<T> buffer = new ArrayList<>();
	private int _size=-1;
	private final int max_buffer_size=1000;
	VirtualList(Supplier<Iterator<T>> iteratorSource,Consumer<Iterator<T>> closer) {
		this.iteratorSource = iteratorSource;
		this.closer = closer;
		}
	
	private void fill_buffer(int index) {
		buffer.clear();
		final Iterator<T> iter= this.iteratorSource.get();
		int idx=0;
		while(iter.hasNext()) {
			final T item = iter.next();
			if(idx>=index) {
				buffer.add(item);
				if(buffer.size()> this.max_buffer_size) break;
				}
			++idx;
			}
		closer.accept(iter);
		this.buffer_index = index;
		}
	private Optional<T> at(int index) {
		if(this.buffer_index<0 || index < this.buffer_index || index>= this.buffer_index+buffer.size()) {
			fill_buffer(index);
			}
		if(index < this.buffer_index || index>= this.buffer_index+buffer.size()) {
			return Optional.empty();
		 	}
		return Optional.of(this.buffer.get(index-this.buffer_index));
		}
	
	@Override
	public T get(int index) {
		Optional<T> opt=at(index);
		if(!opt.isPresent()) {
				throw new IndexOutOfBoundsException(index);
			 	}
		return opt.get();
		}
	
	@Override
	public boolean isEmpty() {
		if(_size<0) {
			final Iterator<T> iter= this.iteratorSource.get();
			boolean found = iter.hasNext();
			closer.accept(iter);
			return !found;
			}
		return _size==0;
		}
	
	
	@Override
	public int size() {
		if(_size<0) {
			int n= 0;
			final Iterator<T> iter= this.iteratorSource.get();
			while(iter.hasNext()) {
				iter.next();
				if(n==Integer.MAX_VALUE) {
					closer.accept(iter);
					throw new IllegalStateException("List is too large ("+_size+")");
					}
				n++;
				}
			closer.accept(iter);
			this._size = n;
			}
		return _size;
		}
	private class MyIterator implements Iterator<T> {
		private int idx=-1;
		private Optional<T> curr=null;
		@Override
		public boolean hasNext() {
			if(curr==null) {
				curr=VirtualList.this.at(idx+1);
				if(!curr.isPresent() && VirtualList.this._size<0) {
					VirtualList.this._size = this.idx;
					}
				}
			return curr.isPresent();
			}
		@Override
		public T next() {
			if(!hasNext()) throw new NoSuchElementException();
			final T item = curr.get();
			this.curr=null;
			if(this.idx==Integer.MAX_VALUE) {
				throw new IllegalStateException("List is too large ("+this.idx+")");
				}
			this.idx++;
			return item;
			}
		}
	
	@Override
	public Iterator<T> iterator() {
		return new MyIterator();
		}
}
