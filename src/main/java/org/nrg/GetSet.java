/**
 * Copyright (c) 2010 Washington University
 */
package org.nrg;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import com.google.common.collect.Iterables;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public class GetSet<E> extends AbstractSet<E> implements Set<E>, Get<E,E> {
	private final Map<E,E> m;
	
	public GetSet(final Map<E,E> m) {
		this.m = m;
	}
	
	/*
	 * (non-Javadoc)
	 * @see java.util.AbstractCollection#add(java.lang.Object)
	 */
	@Override
	public boolean add(final E e) {
		synchronized (m) {
			if (m.containsKey(e)) {
				return false;
			} else {
				m.put(e, e);
				return true;
			}
		}
	}
	
	/*
	 * (non-Javadoc)
	 * @see org.nrg.Get#get(java.lang.Object)
	 */
	public E get(final E e) {
		return m.get(e);
	}
	
	/*
	 * (non-Javadoc)
	 * @see java.util.AbstractCollection#iterator()
	 */
	public Iterator<E> iterator() {
		return Iterables.unmodifiableIterable(m.keySet()).iterator();
	}
	
	/*
	 * (non-Javadoc)
	 * @see java.util.AbstractCollection#size()
	 */
	public int size() {
		return m.size();
	}
}
