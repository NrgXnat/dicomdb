/**
 * Copyright (c) 2006,2010 Washington University
 */
package org.nrg.progress;

/**
 * Interface for progress notification (e.g., for progress bars)
 * This is partially compatible with the Swing ProgressMonitor,
 * though it leaves out a few methods.
 * @author Kevin A. Archie <karchie@wustl.edu>
 */
public interface ProgressMonitorI {
    void setMinimum(int min);
    void setMaximum(int max);
    void setProgress(int current);
    void setNote(String note);
    void close();
    boolean isCanceled();
}
