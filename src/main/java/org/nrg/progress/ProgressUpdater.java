/**
 * Copyright 2010 Washington University
 */
package org.nrg.progress;

import java.io.Closeable;

/**
 * Wrapper around ProgressMonitorI objects providing some additional abstraction.
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public interface ProgressUpdater extends Closeable {
    void initialize(String message);
    void incrementMax();
    void incrementMax(int inc);
    void incrementProgress();
    boolean isCanceled();
    void setNote(String note);
}