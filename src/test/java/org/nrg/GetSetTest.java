/**
 * Copyright 2010 Washington University
 */
package org.nrg;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

import com.google.common.collect.ImmutableSet;


/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public class GetSetTest {
    /**
     * Test method for {@link org.nrg.GetSet#size()}.
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Test
    public void testSize() {
        final Map m = mock(Map.class);
        when(m.size()).thenReturn(42);
        final GetSet gs = new GetSet(m);
        assertEquals(42, gs.size());
    }

    /**
     * Test method for {@link org.nrg.GetSet#add(java.lang.Object)}.
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Test
    public void testAdd() {
        final Object dummy = mock(Object.class);
        final Map m = mock(Map.class);
        when(m.containsKey(same(dummy))).thenReturn(false);
        final GetSet gs = new GetSet(m);
        
        assertTrue(gs.add(dummy));
        verify(m).put(same(dummy), same(dummy));
        
        when(m.containsKey(same(dummy))).thenReturn(true);
        assertFalse(gs.add(dummy));
    }

    /**
     * Test method for {@link org.nrg.GetSet#get(java.lang.Object)}.
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Test
    public void testGet() {
        final Object dummy = mock(Object.class);
        final Map m = mock(Map.class);
        when(m.get(same(dummy))).thenReturn(dummy);
        final GetSet gs = new GetSet(m);
        
        assertSame(dummy, gs.get(dummy));
    }

    /**
     * Test method for {@link org.nrg.GetSet#iterator()}.
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Test
    public void testIterator() {
        final Set<?> s = ImmutableSet.of("A", "B", "C");
        final Map m = mock(Map.class);
        when(m.keySet()).thenReturn(s);
        final GetSet gs = new GetSet(m);
        
        final Iterator i = gs.iterator();
        assertTrue(i.hasNext());
        assertEquals("A", i.next());
        assertEquals("B", i.next());
        assertEquals("C", i.next());
        assertFalse(i.hasNext());
    }

}
