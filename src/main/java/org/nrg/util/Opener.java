package org.nrg.util;

import java.io.IOException;
import java.io.InputStream;

public interface Opener<T> {
    InputStream open(T t) throws IOException;
}