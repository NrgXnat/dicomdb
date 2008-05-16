/**
 * $Id: Utils.java,v 1.1 2006/12/21 22:00:26 karchie Exp $
 * Copyright (c) 2006 Washington University
 */
package org.nrg.dcm;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedList;

/**
 * Assorted useful tidbits
 * @author Kevin A. Archie <karchie@npg.wustl.edu>
 */
public final class Utils {
  private Utils() {};   // prevent instantiation
  
  static public String join(final Collection<String> items, final String delim) {
    if (items.isEmpty()) return "";
    final StringBuilder sb = new StringBuilder();
    final Iterator<String> ii = items.iterator();
    assert ii.hasNext();        // empty collections filtered out above
    sb.append(ii.next());
    while (ii.hasNext()) {
      sb.append(delim);
      sb.append(ii.next());
    }
    return sb.toString();
  }
  
  static public abstract class Mapper<E,V> implements Iterable<V> {
    abstract protected V of(E e);
    
    protected boolean filter(E e) { return true; }
    
    final private List<V> out = new LinkedList<V>();
  
    public Mapper(Iterator<E> ei) {
      while (ei.hasNext()) {
        final E e = ei.next();
        if (filter(e))
          out.add(of(e));
      }
    }
    
    public Mapper(final Collection<E> es) {
      for (final E e : es)
        if (filter(e))
          out.add(of(e));
    }
    
    public Mapper(final E...es) {
      for (final E e : es)
        if (filter(e))
          out.add(of(e));
    }
    
    public final List<V> map() { return new ArrayList<V>(out); }
    
    public final Iterator<V> iterator() { return map().iterator(); }
  }
}
