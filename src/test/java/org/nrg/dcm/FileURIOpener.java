package org.nrg.dcm;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.zip.GZIPInputStream;

import org.nrg.util.IOUtils.Opener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opens URIs that are local file references.
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public class FileURIOpener implements Opener<URI> {
    private final Logger logger = LoggerFactory.getLogger(FileURIOpener.class);
    
    private FileURIOpener() {}

    /*
     * (non-Javadoc)
     * @see org.nrg.util.IOUtils.Opener#open(java.lang.Object)
     */
    @SuppressWarnings("resource")
    public InputStream open(final URI uri) throws IOException {
        logger.debug("opening {} as {}", uri, uri.getPath());
        final String path = uri.getPath();
        final InputStream in = new FileInputStream(uri.getPath());
        return path.endsWith(".gz") ? new GZIPInputStream(in) : in;
    }
    
    private static FileURIOpener instance = new FileURIOpener();
    
    public static FileURIOpener getInstance() { return instance; }
}
