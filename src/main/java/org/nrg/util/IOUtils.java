/**
 * Copyright (c) 2012 Washington University
 */
package org.nrg.util;

import java.io.IOException;
import java.io.InputStream;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public class IOUtils {

    public static interface Opener<T> {
        InputStream open(T t) throws IOException;
    }
    
    private IOUtils() {}

}
