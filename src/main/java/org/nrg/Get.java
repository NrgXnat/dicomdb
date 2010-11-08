/**
 * Copyright (c) 2010 Washington University
 */
package org.nrg;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public interface Get<K,V> {
    V get(K k);
}
