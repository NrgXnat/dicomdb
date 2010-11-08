/**
 * Copyright (c) 2009,2010 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.apache.commons.lang.StringEscapeUtils;
import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.media.DicomDirReader;
import org.dcm4che2.net.TransferCapability;
import org.dcm4che2.util.StringUtils;
import org.nrg.GetSet;
import org.nrg.attr.ConversionFailureException;
import org.nrg.progress.NullProgressUpdater;
import org.nrg.progress.ProgressMonitorI;
import org.nrg.progress.ProgressUpdater;
import org.nrg.progress.ProgressUpdaterFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.common.base.Function;
import com.google.common.base.Joiner;
import com.google.common.base.Predicate;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.SetMultimap;
import com.google.common.collect.Sets;

import static org.nrg.dcm.FixedDicomAttributeIndex.*;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public final class EnumeratedMetadataStore implements DicomMetadataStore {
    private static final String tableName = "Attributes";
    private static final String CREATE_TABLE_OPTION = "table";
    private static final String DICOMDIR = "DICOMDIR";

    private static final String DBPREFIX = "org.nrg.dcm";
    private static final String DBSUFFIX = "-db";
    private static final String PROP_RETAIN_DB = "org.nrg.DicomDB.retain-db";

    private static final String CONSTRUCTOR_FAILED_SEARCHING = "Constructor failed during search for files";

    private static final String COMMIT = "COMMIT";
    private static final String ROLLBACK = "ROLLBACK";

    private static final Map<String,String> EMPTY_OPTIONS = Collections.emptyMap();
    private static final Map<DicomAttributeIndex,String> UNCONSTRAINED = Collections.emptyMap();
    private static final ProgressUpdaterFactory progressUpdaterFactory = ProgressUpdaterFactory.getFactory();

    private final Logger logger = LoggerFactory.getLogger(EnumeratedMetadataStore.class);
    private final Connection db;
    private final Collection<File> dbFiles;

    private final GetSet<DicomAttributeIndex> columns;

    /**
     * 
     */
    public EnumeratedMetadataStore(final Iterator<File> files, final Collection<DicomAttributeIndex> indices,
            final Map<String,String> options, final ProgressUpdater progress)
    throws IOException,SQLException {
         columns = new GetSet<DicomAttributeIndex>(
                new TreeMap<DicomAttributeIndex,DicomAttributeIndex>(
                        new Comparator<DicomAttributeIndex>() {
                            public int compare(DicomAttributeIndex i0, DicomAttributeIndex i1) {
                                return i0.getColumnName().compareTo(i1.getColumnName());
                            }
                        }));

        columns.add(SOPClassUID);
        columns.add(TransferSyntaxUID);
        columns.add(StudyInstanceUID);
        columns.add(SeriesInstanceUID);

        columns.addAll(indices);

        final StringBuilder createTable = new StringBuilder("CREATE ");
        if (options.containsKey(CREATE_TABLE_OPTION)) {
            createTable.append(options.get(CREATE_TABLE_OPTION));
            createTable.append(" ");
            options.remove(CREATE_TABLE_OPTION);      // don't pass this to hsqldb
        }
        createTable.append("TABLE ");
        createTable.append(tableName);
        createTable.append(" ( path VARCHAR(4096) PRIMARY KEY");
        for (final DicomAttributeIndex i : columns) {
            createTable.append(", ").append(i.getColumnName()).append(" VARCHAR(1024)");
        }
        createTable.append(" );");
        logger.trace("SQL command: {}", createTable);

        //  don't need this file, but we use the name
        final File dbf = File.createTempFile(DBPREFIX, DBSUFFIX);
        dbf.deleteOnExit(); // add delete on exit in case this thread dies

        final StringBuilder sb = new StringBuilder("jdbc:hsqldb:file:");
        sb.append(dbf.getPath());
        for (final String opt : options.keySet()) {
            sb.append(";");
            sb.append(opt);
            sb.append("=");
            sb.append(options.get(opt));
        }

        final String user = "sa";
        final String password = "";

        try {
            Class.forName("org.hsqldb.jdbcDriver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
        db = DriverManager.getConnection(sb.toString(), user, password);
        db.setAutoCommit(false);

        final Statement statement = db.createStatement();
        try {
            statement.executeUpdate(createTable.toString());
            statement.executeUpdate("CREATE INDEX study_idx ON " + tableName + " (StudyInstanceUID);");
            statement.executeUpdate("CREATE INDEX series_idx ON " + tableName + " (SeriesInstanceUID);");
        } finally {
            statement.close();
        }

        if ("true".equals(System.getProperty(PROP_RETAIN_DB))) {
            dbFiles = Collections.emptySet();
        } else {
            dbFiles = Lists.transform(Arrays.asList("", ".properties", ".script", ".data", ".backup", ".log", ".lck"),
                    new Function<String,File>() {
                public File apply(final String suffix) {
                    return new File(dbf.getPath() + suffix);
                };
            });
        }
        for (final File f : dbFiles) {
            f.deleteOnExit();
        }

        // findDataFiles() must come after DirectoryRecord factory configuration
        try {
            findDataFiles(files, progress);
        } catch (SQLException e) {
            logger.error(CONSTRUCTOR_FAILED_SEARCHING, e);
            dispose();
            throw e;
        } catch (Error e) {
            logger.error(CONSTRUCTOR_FAILED_SEARCHING, e);
            dispose();
            throw e;
        } catch (RuntimeException e) {
            logger.error(CONSTRUCTOR_FAILED_SEARCHING, e);
            dispose();
            throw e;
        }

        progress.close();
    }

    public EnumeratedMetadataStore(final Iterable<File> files,
            final Collection<DicomAttributeIndex> indices,
            final Map<String,String> options,
            final ProgressMonitorI pm)
    throws IOException,SQLException {
        this(files.iterator(), indices, options, progressUpdaterFactory.build(files, pm));
    }

    public EnumeratedMetadataStore(final Collection<File> files,
            final Collection<DicomAttributeIndex> indices)
    throws SQLException,IOException {
        this(files.iterator(), indices, EMPTY_OPTIONS, new NullProgressUpdater());
    }

    private static final class UserCanceledOperationException extends Exception {
        private static final long serialVersionUID = 1L;
    }

    /**
     * Uses the given Statement to add the given attributes from the given file
     * to the store. Does NOT commit the change.
     * @param s SQL Statement
     * @param f DICOM file (must be canonical)
     * @param attrs attributes from the file
     * @throws IOException
     * @throws SQLException
     */
    private void add(final Statement s, final File f, final DataSetAttrs attrs)
    throws IOException,SQLException {
        if (f.isDirectory() || !f.getPath().equals(f.getCanonicalPath())) {
            throw new IllegalArgumentException("must be a canonical path for a DICOM file");
        }
        final String insert = buildInsertStatement(f.getPath(), attrs);
        logger.trace("add: {}", insert);
        try {
            final int updated = s.executeUpdate(insert);
            assert 1 == updated;
        } catch (SQLException ignore) {
            // most likely a multiple addition
            // TODO: can we verify this?
        }
    }

    private void add(final Statement s, final File f)
    throws IOException,SQLException {
        add(s, f, new DataSetAttrs(f, columns));
    }

    private void addAll(final Statement s, final Iterable<File> fs, final ProgressUpdater progress)
    throws UserCanceledOperationException,SQLException {
        for (final File f : fs) {
            if (progress.isCanceled()) {
                throw new UserCanceledOperationException();
            }
            try {
                add(s, f, new DataSetAttrs(f, columns));
            } catch (IOException e) {
                logger.info("file " + f + " not cached", e);
            }
            progress.incrementProgress();
        }
    }

    /*
     * (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#add(java.io.File, org.dcm4che2.data.DicomObject)
     */
    public void add(final File f, final DicomObject o)
    throws IOException,SQLException {
        final Statement s = db.createStatement();
        try {
            add(s, f.getCanonicalFile(), new DataSetAttrs(o, columns));
        } finally {
            s.close();
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#add(java.lang.Iterable, org.nrg.dcm.ProgressMonitorI)
     */
    public void add(final Iterable<File> files, final ProgressMonitorI pm)
    throws IOException, SQLException {
        findDataFiles(files, progressUpdaterFactory.build(files, pm));
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#add(java.lang.Iterable)
     */
    public void add(final Iterable<File> files) throws IOException, SQLException {
        findDataFiles(files, new NullProgressUpdater());
    }

    /*
     * (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#dispose()
     */
    public void dispose() {
        try {
            final Statement s = db.createStatement();
            try {
                s.executeUpdate("SHUTDOWN IMMEDIATELY");
            } finally {
                s.close();
            }
        } catch (SQLException e) {
            logger.warn("Error shutting down database", e);
        } finally {
            try {
                db.close();
            } catch (SQLException e) {
                logger.warn("Error closing database", e);
            } finally {
                for (final File f : dbFiles) {
                    f.delete();
                }       
            }
        }
    }

    /*
     * (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#remove(java.util.Map)
     */
    public void remove(final Map<DicomAttributeIndex,String> constraints) throws SQLException {
        final StringBuilder sb = new StringBuilder("DELETE FROM ");
        sb.append(tableName);
        appendConstraints(sb, constraints);
        final Statement s = db.createStatement();
        try {
            final int count = s.executeUpdate(sb.toString());
            s.executeUpdate(COMMIT);
            logger.trace("Removed " + count + " objects");
        } finally {
            s.close();
        }
    }

    /*
     * (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#remove(java.lang.Iterable)
     */
    public void remove(final Iterable<File> files) throws SQLException {
        if (!files.iterator().hasNext()) {
            return;
        }
        final StringBuilder sb = new StringBuilder("DELETE FROM ");
        sb.append(tableName);
        sb.append(" WHERE path IN (");
        Joiner.on(",").appendTo(sb, Iterables.transform(files, new Function<File,String>() {
            public String apply(final File f) {
                return "'" + f.getPath() + "'";
            }
        }));
        sb.append(")");
        final Statement s = db.createStatement();
        try {
            final int count = s.executeUpdate(sb.toString());
            logger.debug("{} files removed", count);
            s.executeUpdate(COMMIT);
        } finally {
            s.close();
        }
    }


    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getDataFiles()
     */
    public Set<File> getDataFiles() throws SQLException {
        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery("SELECT path FROM " + tableName);
            try {
                final Set<File> files = Sets.newLinkedHashSet();
                while (rs.next()) {
                    files.add(new File(rs.getString(1)));
                }
                return files;
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getFilesForValues(java.util.Map, java.util.Map)
     */
    public Set<File> getFilesForValues(Map<DicomAttributeIndex,String> values,
            Map<DicomAttributeIndex,ConversionFailureException> failed) throws IOException,
            SQLException {
        if (values.isEmpty()) {       // special case: no constraints means all files
            return getDataFiles();
        }

        updateCache(values.keySet(), null);

        final StringBuilder sb = new StringBuilder("SELECT path FROM ");
        sb.append(tableName);
        appendConstraints(sb, values);

        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery(sb.toString());
            try {
                final Set<File> files = Sets.newLinkedHashSet();
                while (rs.next()) {
                    final String path = rs.getString(1);
                    if (rs.wasNull()) throw new IOException("NULL path value in cache");
                    assert path != null;
                    files.add(new File(path));
                }
                return files;
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getSize()
     */
    public int getSize() throws SQLException {
        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + tableName);
            try {
                rs.next();
                return rs.getInt(1);
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getTransferCapabilities(java.lang.String)
     */
    public TransferCapability[] getTransferCapabilities(final String role, final Map<DicomAttributeIndex,String> constraints)
    throws SQLException {
        final StringBuilder sb = new StringBuilder("SELECT DISTINCT SOPClassUID, TransferSyntaxUID FROM ");
        sb.append(tableName);
        appendConstraints(sb, constraints);
        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery(sb.toString());
            try {
                return extractTransferCapabilities(role, rs);
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getTransferCapabilities(java.lang.String, java.lang.Iterable)
     */
    public TransferCapability[] getTransferCapabilities(String role,
            Iterable<File> files) throws SQLException {
        final StringBuilder sb = new StringBuilder("SELECT DISTINCT SOPClassUID, TransferSyntaxUID FROM ");
        sb.append(tableName).append(" WHERE path IN ('");
        Joiner.on("','").appendTo(sb, Iterables.transform(files, new Function<File,String>() {
            public String apply(final File f) {
                return f.getPath();
            }
        }));
        sb.append("')");

        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery(sb.toString());
            try {
                return extractTransferCapabilities(role, rs);
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getUniqueCombinations(java.util.Collection, java.util.Map)
     */
    public Set<Map<DicomAttributeIndex,String>> getUniqueCombinations(
            final Collection<DicomAttributeIndex> tags, final Map<DicomAttributeIndex,ConversionFailureException> failed)
            throws IOException, SQLException {
        return getUniqueCombinationsGivenValues(UNCONSTRAINED, tags, failed);
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getUniqueCombinationsGivenValues(java.util.Map, java.util.Collection, java.util.Map)
     */
    public Set<Map<DicomAttributeIndex,String>> getUniqueCombinationsGivenValues(
            final Map<DicomAttributeIndex,String> given, final Collection<DicomAttributeIndex> requested,
            final Map<DicomAttributeIndex,ConversionFailureException> failed)
            throws IOException,SQLException {
        if (requested.isEmpty()) {
            return Collections.emptySet();
        }

        final Set<DicomAttributeIndex> dependencies = Sets.newLinkedHashSet();
        dependencies.addAll(requested);
        dependencies.addAll(given.keySet());
        updateCache(dependencies, null);

        final List<DicomAttributeIndex> req = Lists.newArrayList(requested);
        StringBuilder sb = new StringBuilder("SELECT DISTINCT ");
        final Joiner joiner = Joiner.on(", ");
        joiner.appendTo(sb, Iterables.transform(req,
                new Function<DicomAttributeIndex,String>() {
            public String apply(final DicomAttributeIndex i) {
                return columns.get(i).getColumnName();
            }
        }));

        sb.append(" FROM ");
        sb.append(tableName);
        appendConstraints(sb, given);

        final Set<Map<DicomAttributeIndex,String>> combs = Sets.newHashSet();
        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery(sb.toString());
            try {
                while (rs.next()) {
                    final Map<DicomAttributeIndex,String> vals = Maps.newHashMap();
                    int i = 1;
                    for (final DicomAttributeIndex index : req) {
                        final String val = rs.getString(i++);
                        if (val != null) {
                            vals.put(columns.get(index),val);
                        }
                    }
                    combs.add(vals);
                }
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }

        return combs;
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getUniqueValues(int)
     */
    public Set<String> getUniqueValues(final DicomAttributeIndex index)
    throws ConversionFailureException,IOException,SQLException {
        final Map<DicomAttributeIndex,ConversionFailureException> failed = Maps.newHashMap();
        final SetMultimap<DicomAttributeIndex,String> values = getUniqueValues(Collections.singleton(index), failed);
        if (failed.isEmpty()) {
            return values.get(index);
        } else {
            throw failed.get(index);
        }
    }

    /* (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getUniqueValues(java.util.Collection, java.util.Map)
     */
    public SetMultimap<DicomAttributeIndex,String> getUniqueValues(final Collection<DicomAttributeIndex> tags,
            final Map<DicomAttributeIndex,ConversionFailureException> failed)
            throws IOException,SQLException {
        final Map<DicomAttributeIndex,String> constraints = Collections.emptyMap();
        return getUniqueValuesGiven(constraints, tags, failed);
    }

    /*
     * (non-Javadoc)
     * @see org.nrg.dcm.DicomMetadataStore#getUniqueValuesGiven(java.util.Map, java.util.Collection, java.util.Map)
     */
    public SetMultimap<DicomAttributeIndex,String> getUniqueValuesGiven(Map<DicomAttributeIndex,String> given,
            Collection<DicomAttributeIndex> requested, Map<DicomAttributeIndex,ConversionFailureException> failed)
            throws IOException,SQLException {
        if (requested.isEmpty()) {
            return ImmutableSetMultimap.of();
        }
        updateCache(Sets.newLinkedHashSet(requested), null);
        final StringBuilder sb = new StringBuilder("SELECT DISTINCT ");
        final Joiner joiner = Joiner.on(",");
        joiner.appendTo(sb, Iterables.transform(requested,
                new Function<DicomAttributeIndex,String>() {
            public String apply(final DicomAttributeIndex i) {
                return i.getColumnName();
            }
        }));
        sb.append(" FROM ").append(tableName);
        appendConstraints(sb, given);

        final SetMultimap<DicomAttributeIndex,String> values = HashMultimap.create();
        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery(sb.toString());
            try {
                while (rs.next()) {
                    int i = 0;
                    for (final DicomAttributeIndex tag : requested) {
                        values.put(tag, rs.getString(++i));
                    }
                }
                return values;
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }

    public Map<File,Map<DicomAttributeIndex,String>>
    getValuesForFilesMatching(final Collection<DicomAttributeIndex> tags,
            final Map<DicomAttributeIndex,String> constraints)
            throws SQLException {
        // Make a local copy to protect against asynchronous changes
        final Set<DicomAttributeIndex> ts = ImmutableSet.copyOf(tags);

        updateCache(ts, null);

        final StringBuilder sb = new StringBuilder("SELECT path");
        for (final DicomAttributeIndex tag : ts) {
            sb.append(", ").append(tag.getColumnName());
        }
        sb.append(" FROM ").append(tableName);
        appendConstraints(sb, constraints);

        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery(sb.toString());
            try {
                final Map<File,Map<DicomAttributeIndex,String>> values = Maps.newLinkedHashMap();
                while (rs.next()) {
                    final Map<DicomAttributeIndex,String> fvs = Maps.newLinkedHashMap();
                    values.put(new File(rs.getString(1)), fvs);
                    int i = 2;
                    for (final DicomAttributeIndex tag : ts) {
                        fvs.put(tag, rs.getString(i++));
                    }
                }
                return values;
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }


    /**
     * Appends a WHERE clause for the given value constraints to the given StringBuilder
     * @param sb destination for the WHERE clause
     * @param constraints tag->value constraints for the WHERE clause
     * @return sb
     */
    private StringBuilder appendConstraints(final StringBuilder sb, final Map<DicomAttributeIndex,String> constraints) {
        if (!constraints.isEmpty()) {
            sb.append(" WHERE ");
            final Joiner joiner = Joiner.on(" AND ");
            joiner.appendTo(sb, Iterables.transform(constraints.entrySet(),
                    new Function<Map.Entry<DicomAttributeIndex,String>,String>() {
                public String apply(final Map.Entry<DicomAttributeIndex,String> me) {
                    return String.format("%s='%s'",
                            me.getKey().getColumnName(), StringEscapeUtils.escapeSql(me.getValue()));
                }
            }));
        }
        return sb;   
    }

    private void findDataFiles(final Iterable<File> infiles, final ProgressUpdater progress)
    throws SQLException {
        logger.trace("findDataFiles({}, progress)", infiles);
        findDataFiles(infiles.iterator(), progress);
    }

    /**
     * Walks the given files to find DICOM files.
     * If a directory contains a DICOMDIR, we stop descending that way
     * and assume that the DICOMDIR catalogs all DICOM files.
     * @param dir root directory for search
     * @throws IOException
     */
    private synchronized void findDataFiles(final Iterator<File> infiles, final ProgressUpdater progress)
    throws SQLException {
        logger.trace("findDataFiles({}, progress", infiles);
        final Set<File> directories = Sets.newLinkedHashSet();

        progress.initialize("Scanning directories...");   // TODO: localize

        final Statement s = db.createStatement();
        try {
            while (infiles.hasNext()) {
                final File file = infiles.next();
                if (progress.isCanceled()) {
                    throw new UserCanceledOperationException();
                }
                final File cfile;
                try {
                    cfile = file.getCanonicalFile();
                } catch (IOException e) {
                    logger.debug("could not canonicalize " + file + ", skipping", e);
                    continue;
                }
                if (cfile.isDirectory()) {
                    directories.add(cfile);
                    progress.incrementMax();
                } else if (DICOMDIR.equals(cfile.getName())) {
                    // If this is a DICOMDIR, it indexes lots of files.
                    try {
                        final DicomDirReader dcd = new DicomDirReader(cfile);
                        try {
                            final File dir = cfile.getParentFile();
                            final Collection<File> fs = readFileSetRecords(dir, dcd, dcd.findFirstRootRecord());
                            progress.incrementMax(fs.size());
                            addAll(s, fs, progress);
                        } finally {
                            dcd.close();
                        }
                    } catch (IOException e) {
                        logger.info("DICOMDIR processing failed for " + cfile, e);
                    }
                } else {
                    try {
                        add(s, cfile);
                    } catch (IOException e) {
                        logger.info("file " + cfile + " not cached", e);
                    }
                    progress.incrementMax();
                    progress.incrementProgress();
                }
            }

            // Walk through the given directories and all their subdirectories.
            // Because directories is a LinkedHashSet, the iterator is FIFO (like a Queue),
            // but add()ing a directory that's already present doesn't add a second instance.
            for (Iterator<File> di = directories.iterator(); di.hasNext(); ) {
                final File dir = di.next();
                di.remove();

                progress.incrementProgress();
                try {
                    // This iterator should be only real directories, but filesystem contents change.
                    if (!dir.isDirectory() || !dir.getPath().equals(dir.getCanonicalPath())) {
                        continue;
                    }
                } catch (IOException e) {
                    continue;
                }

                if (progress.isCanceled()) {
                    s.executeUpdate(ROLLBACK);
                    return;
                }
                progress.setNote(dir.getPath());

                boolean dirsAdded = false;

                final File dcmdir = new File(dir, DICOMDIR);
                if (dcmdir.exists()) {
                    // If there's a DICOMDIR in this directory, assume that it indexes all files
                    // in this directory and its subdirectories.
                    try {
                        final DicomDirReader dcd = new DicomDirReader(dcmdir);
                        try {
                            final Collection<File> fs = readFileSetRecords(dir, dcd, dcd.findFirstRootRecord());
                            progress.incrementMax(fs.size());
                            addAll(s, fs, progress);
                        } finally {
                            dcd.close();
                        }
                    } catch (IOException e) {
                        logger.info("DICOMDIR processing failed for " + dcmdir, e);
                    }
                } else {
                    final File[] contents = dir.listFiles();
                    if (null == contents) {
                        logger.error("Unable to list contents of {}", dir);
                    } else {
                        for (final File file : contents) {
                            try {
                                final File cfile = file.getCanonicalFile();
                                if (file.isDirectory()) {
                                    // Try not to follow symbolic links (this is an imperfect kludge)
                                    if (cfile.getPath().equals(file.getAbsolutePath())) {
                                        directories.add(cfile);
                                        progress.incrementMax();
                                        dirsAdded = true;
                                    }
                                } else {
                                    add(s, cfile);
                                }
                            } catch (IOException ignore) {
                            } finally {
                                progress.incrementProgress();
                            }
                        }

                        // If we've added any directories, need to rebuild the iterator.
                        if (dirsAdded) {
                            di = directories.iterator();
                        }
                    }
                }
            }

            // Finished without user cancel or exception; commit the db changes
            s.execute(COMMIT);
        } catch (UserCanceledOperationException e) {
            s.execute(ROLLBACK);
        } catch (SQLException e) {
            s.execute(ROLLBACK);
            throw e;
        } catch (RuntimeException e) {
            s.execute(ROLLBACK);
            throw e;
        } catch (Error e) {
            s.execute(ROLLBACK);
            throw e;
        } finally {
            s.close();
        }
    }

    private String buildInsertStatement(final String path, final DataSetAttrs dsa) {
        final Map<String,String> assignments = Maps.newLinkedHashMap();
        for (final DicomAttributeIndex index: columns) {
            try {
                final String v = dsa.get(index);
                if (null != v) {
                    assignments.put(index.getColumnName(), v);
                }
            } catch (ConversionFailureException skip) {}
        }

        final StringBuilder sb = new StringBuilder("INSERT INTO ");
        sb.append(tableName);
        sb.append("(path");
        for (final String col : assignments.keySet()) {
            sb.append(", ").append(col);
        }

        sb.append(") VALUES(");
        sb.append("'").append(StringEscapeUtils.escapeSql(path)).append("'");
        for (final Map.Entry<String,String> me : assignments.entrySet()) {
            sb.append(", '").append(StringEscapeUtils.escapeSql(me.getValue())).append("'");
        }
        sb.append(");");
        return sb.toString();
    }

    /**
     * Walks the entries of a DICOMDIR file set to extract the image file information.
     */
    private synchronized Collection<File> readFileSetRecords(final File dir, final DicomDirReader dcd,
            final DicomObject fsRecord)
            throws IOException {
        final List<File> files = Lists.newArrayList();

        for (DicomObject r = fsRecord; r != null; r = dcd.findNextSiblingRecord(r)) try {
            if (r.contains(Tag.ReferencedFileID)) {
                // dcm4che breaks fields on the same character used as pathname separator ('\')
                // this isn't such a bad thing, because we want to use the os-appropriate separator anyway
                final File file = new File(dir, StringUtils.join(r.getStrings(Tag.ReferencedFileID), File.separatorChar)).getCanonicalFile();
                assert file.getCanonicalPath().equals(file.getPath());
                if (file.exists()) {
                    final DirectoryRecord.Type type = DirectoryRecord.Type.getInstance(r.getString(Tag.DirectoryRecordType));
                    if (DirectoryRecord.Type.INSTANCE.equals(type)) {
                        files.add(file);
                    }
                }
            }

            final DicomObject child = dcd.findFirstChildRecord(r);
            if (child != null) {
                files.addAll(readFileSetRecords(dir, dcd, child));
            }
        } catch (IOException e) {   // IOException is bad news for our ability to continue
            throw e;
        } catch (Exception e) { // Other exceptions are troubling but not necessarily disasters
            logger.error("Error reading DICOMDIR " + dir.getPath() + " directory record: " + e.getMessage());
            logger.error("Record object: " + r);
        }

        return files;
    }

    private synchronized void updateCache(final Set<DicomAttributeIndex> tags, final ProgressMonitorI pm)
    throws SQLException {
        final Set<DicomAttributeIndex> newTags = Sets.difference(tags, columns);
        if (!newTags.isEmpty()) {
            addTableColumns(tags);
            recache(tags, pm);
        }
    }

    private void addTableColumn(final DicomAttributeIndex index)
    throws SQLException {
        if (!columns.contains(index)) {
            final StringBuilder sb = new StringBuilder("ALTER TABLE ");
            sb.append(tableName).append(" ADD COLUMN ");
            sb.append(index.getColumnName()).append(" VARCHAR(2048)");
            final Statement s = db.createStatement();
            try {
                s.executeUpdate(sb.toString());
                s.executeUpdate(COMMIT);
            } finally {
                s.close();
            }
        }
    }

    private void addTableColumns(final Iterable<DicomAttributeIndex> indices)
    throws SQLException {
        for (final DicomAttributeIndex index : indices) {
            addTableColumn(index);
        }
    }

    private String buildUpdateStatement(final String path, final DataSetAttrs dsa) {
        final Iterable<String> assignments = Iterables.transform(Iterables.filter(dsa,
                new Predicate<DicomAttributeIndex>() {
            public boolean apply(final DicomAttributeIndex i) {
                return null != dsa.getString(i);
            }
        }),
        new Function<DicomAttributeIndex,String>() {
            public String apply(final DicomAttributeIndex i) {
                return String.format("%s='%s'", i.getColumnName(),
                        StringEscapeUtils.escapeSql(dsa.getString(i)));
            }
        });
        if (Iterables.isEmpty(assignments)) {
            final StringBuilder sb = new StringBuilder("UPDATE ");
            sb.append(tableName).append(" SET ");
            Joiner.on(", ").appendTo(sb, assignments);
            sb.append(" WHERE path='");
            sb.append(StringEscapeUtils.escapeSql(path));
            sb.append("';");
            return sb.toString();
        } else {
            return null;
        }
    }


    /**
     * Recache the indicated tags for all files.  This is expensive.
     * @param tags
     * @param pm
     * @throws SQLException
     */
    private void recache(final Collection<DicomAttributeIndex> tags, final ProgressMonitorI pm)
    throws SQLException {
        if (tags.isEmpty()) { return; }
        int progress = 0;
        if (null != pm) {
            pm.setMinimum(0);
            pm.setProgress(progress);
            pm.setMaximum(getSize());
        }
        final Statement s = db.createStatement();
        try {
            for (final File f : getDataFiles()) {
                // Try reading the file as a DICOM object.
                final DataSetAttrs attrs;
                try {
                    attrs = new DataSetAttrs(f, tags);
                } catch (IOException e) {
                    if (null != pm) {
                        pm.setProgress(++progress);
                    }
                    continue;   // not a DICOM object; move on to next file
                }

                // Add this file and all current tags to the db
                final String insert = buildUpdateStatement(f.getPath(), attrs);
                if (null != insert) {
                    final int updated = s.executeUpdate(insert);
                    s.executeUpdate(COMMIT);
                    assert 1 == updated;
                }
                if (null != pm) {
                    pm.setProgress(++progress);
                }
            }
        } finally {
            s.close();
        }
    }

    private static TransferCapability[] extractTransferCapabilities(final String role, final ResultSet rs)
    throws SQLException {
        final Map<String,Set<String>> tcmap = Maps.newLinkedHashMap();
        while (rs.next()) {
            final String scuid = rs.getString(1);
            if (!tcmap.containsKey(scuid)) {
                tcmap.put(scuid, new LinkedHashSet<String>());
            }
            tcmap.get(scuid).add(rs.getString(2));
        }
        final List<TransferCapability> tcs = Lists.newArrayList();
        for (Map.Entry<String,Set<String>> e : tcmap.entrySet()) {
            tcs.add(new TransferCapability(e.getKey(), e.getValue().toArray(new String[0]), role));
        }
        return tcs.toArray(new TransferCapability[0]);
    }


    public void dumpTable(final PrintStream out) throws SQLException {
        final Statement s = db.createStatement();
        try {
            final ResultSet rs = s.executeQuery("SELECT * FROM " + tableName);
            try {
                final ResultSetMetaData md = rs.getMetaData();
                for (int i = 1; i <= md.getColumnCount(); i++) {
                    out.print(md.getColumnLabel(i));
                    out.print("\t");
                }
                out.println();
                while (rs.next()) {
                    for (int i = 1; i <= md.getColumnCount(); i++) {
                        out.print(rs.getString(i));
                        out.print("\t");
                    }
                    out.println();
                }
            } finally {
                rs.close();
            }
        } finally {
            s.close();
        }
    }
}
