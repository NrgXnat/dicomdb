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
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

import org.apache.commons.lang.StringEscapeUtils;
import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.media.DicomDirReader;
import org.dcm4che2.net.TransferCapability;
import org.dcm4che2.util.StringUtils;
import org.nrg.attr.ConversionFailureException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
  private static final Map<Integer,String> UNCONSTRAINED = Collections.emptyMap();

  private final Logger logger = LoggerFactory.getLogger(EnumeratedMetadataStore.class);
  private final Connection db;
  private final Collection<File> dbFiles;
  private final Collection<File> roots;

  private final SortedMap<Integer,String> tagToCol = new TreeMap<Integer,String>();

  /**
   * 
   */
  public EnumeratedMetadataStore(final Collection<File> files, final Iterable<Integer> tags, final Map<String,String> options, final ProgressMonitorI pn)
  throws IOException,SQLException {
    roots = new ArrayList<File>(files);

    tagToCol.put(Tag.SOPClassUID, "sop_class_uid");
    tagToCol.put(Tag.TransferSyntaxUID, "transfer_syntax_uid");
    tagToCol.put(Tag.StudyInstanceUID, "study_instance_uid");
    tagToCol.put(Tag.SeriesInstanceUID, "series_instance_uid");
    for (final Integer tag : tags) {
      if (!tagToCol.containsKey(tag)) {
        tagToCol.put(tag, makeColumnName(tag));
      }
    }

    final StringBuilder createTable = new StringBuilder("CREATE ");
    if (options.containsKey(CREATE_TABLE_OPTION)) {
      createTable.append(options.get(CREATE_TABLE_OPTION));
      createTable.append(" ");
      options.remove(CREATE_TABLE_OPTION);      // don't pass this to hsqldb
    }
    createTable.append("TABLE ");
    createTable.append(tableName);
    createTable.append(" ( path VARCHAR(4096) PRIMARY KEY");
    for (final Map.Entry<Integer,String> me : tagToCol.entrySet()) {
      createTable.append(", ").append(me.getValue()).append(" VARCHAR(1024)");
    }
    createTable.append(" );");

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
      statement.executeUpdate("CREATE INDEX study_idx ON " + tableName + " (study_instance_uid);");
      statement.executeUpdate("CREATE INDEX series_idx ON " + tableName + " (series_instance_uid);");
    } finally {
      statement.close();
    }

    if ("true".equals(System.getProperty(PROP_RETAIN_DB))) {
      dbFiles = Collections.emptySet();
    } else {
      dbFiles = new Utils.Mapper<String,File>("", ".properties", ".script", ".data", ".backup", ".log", ".lck") {
        public File of(final String suffix) {
          return new File(dbf.getPath() + suffix);
        }
      }.map();
    }
    for (final File f : dbFiles) {
      f.deleteOnExit();
    }

    // findDataFiles() must come after DirectoryRecord factory configuration
    try {
      findDataFiles(files, pn);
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

    if (null != pn) {
      pn.close();
    }
  }

  public EnumeratedMetadataStore(final Collection<File> files, final Iterable<Integer> tags)
  throws SQLException,IOException {
    this(files, tags, EMPTY_OPTIONS, null);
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
    add(s, f, new DataSetAttrs(f, tagToCol.keySet()));
  }

  private int addAll(final Statement s, final Iterable<File> fs, final ProgressMonitorI pn, int progress)
  throws UserCanceledOperationException,SQLException {
    for (final File f : fs) {
      if (null != pn && pn.isCanceled()) {
        throw new UserCanceledOperationException();
      }
      try {
        add(s, f, new DataSetAttrs(f, tagToCol.keySet()));
      } catch (IOException e) {
        logger.info("file " + f + " not cached", e);
      }
      if (null != pn) {
        pn.setProgress(++progress);
      }
    }
    return progress;
  }

  /*
   * (non-Javadoc)
   * @see org.nrg.dcm.DicomMetadataStore#add(java.io.File, org.dcm4che2.data.DicomObject)
   */
  public void add(final File f, final DicomObject o)
  throws IOException,SQLException {
    final Statement s = db.createStatement();
    try {
      add(s, f.getCanonicalFile(), new DataSetAttrs(o, tagToCol.keySet()));
    } finally {
      s.close();
    }
  }

  /* (non-Javadoc)
   * @see org.nrg.dcm.DicomMetadataStore#add(java.lang.Iterable, org.nrg.dcm.ProgressMonitorI)
   */
  public void add(final Iterable<File> files, final ProgressMonitorI pm)
  throws IOException, SQLException {
    findDataFiles(files, pm);
  }

  /* (non-Javadoc)
   * @see org.nrg.dcm.DicomMetadataStore#add(java.lang.Iterable)
   */
  public void add(final Iterable<File> files) throws IOException, SQLException {
    findDataFiles(files, null);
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
  public void remove(final Map<Integer,String> constraints) throws SQLException {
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
    final Iterator<File> fi = files.iterator();
    if (!fi.hasNext()) {
      return;
    }
    final StringBuilder sb = new StringBuilder("DELETE FROM ");
    sb.append(tableName);
    sb.append(" WHERE path IN (");
    DicomUtils.join(sb, new Utils.Mapper<File,String>(fi) {
      public final String of(final File f) {
        return "'" + f.getPath() + "'";
      }
    }, ",");
    sb.append(")");
    final Statement s = db.createStatement();
    try {
      final int count = s.executeUpdate(sb.toString());
      s.executeUpdate(COMMIT);
      logger.trace("Removed " + count + " objects");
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
        final Set<File> files = new LinkedHashSet<File>();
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
  public Set<File> getFilesForValues(Map<Integer, String> values,
      Map<Integer, ConversionFailureException> failed) throws IOException,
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
        final Set<File> files = new LinkedHashSet<File>();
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
  public TransferCapability[] getTransferCapabilities(final String role, final Map<Integer,String> constraints)
  throws SQLException {
    final StringBuilder sb = new StringBuilder("SELECT DISTINCT sop_class_uid, transfer_syntax_uid FROM ");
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
    final StringBuilder sb = new StringBuilder("SELECT DISTINCT sop_class_uid, transfer_syntax_uid FROM ");
    sb.append(tableName).append(" WHERE path IN ('");
    DicomUtils.join(sb, files, "','");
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
  public Set<Map<Integer, String>> getUniqueCombinations(
      final Collection<Integer> tags, final Map<Integer,ConversionFailureException> failed)
      throws IOException, SQLException {
    return getUniqueCombinationsGivenValues(UNCONSTRAINED, tags, failed);
  }

  /* (non-Javadoc)
   * @see org.nrg.dcm.DicomMetadataStore#getUniqueCombinationsGivenValues(java.util.Map, java.util.Collection, java.util.Map)
   */
  public Set<Map<Integer,String>> getUniqueCombinationsGivenValues(
      final Map<Integer,String> given, final Collection<Integer> requested,
      final Map<Integer,ConversionFailureException> failed)
      throws IOException,SQLException {
    if (requested.isEmpty()) {
      return Collections.emptySet();
    }

    final SortedSet<Integer> allTags = new TreeSet<Integer>(requested);
    allTags.addAll(given.keySet());
    updateCache(allTags, null);

    final SortedSet<Integer> tags = new TreeSet<Integer>(requested);

    StringBuilder sb = new StringBuilder("SELECT DISTINCT ");
    DicomUtils.join(sb,
        new Utils.Mapper<Integer,String>(tags) {
      public String of(Integer i) { return tagToCol.get(i); }
    }.map(),
    ", ");

    sb.append(" FROM ");
    sb.append(tableName);
    appendConstraints(sb, given);

    final Set<Map<Integer,String>> combs = new HashSet<Map<Integer,String>>();
    final Statement s = db.createStatement();
    try {
      final ResultSet rs = s.executeQuery(sb.toString());
      try {
        while (rs.next()) {
          final Map<Integer,String> vals = new HashMap<Integer,String>();
          int i = 1;
          for (final int tag : tags) {
            final String val = rs.getString(i++);
            if (val != null) {
              vals.put(tag,val);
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
  public Set<String> getUniqueValues(final int tag)
  throws ConversionFailureException,IOException,SQLException {
    final Map<Integer,ConversionFailureException> failed = new HashMap<Integer,ConversionFailureException>();
    final Map<Integer,Set<String>> values = getUniqueValues(Collections.singleton(tag), failed);
    if (failed.isEmpty()) {
      return values.get(tag);
    } else {
      throw failed.get(tag);
    }
  }

  /* (non-Javadoc)
   * @see org.nrg.dcm.DicomMetadataStore#getUniqueValues(java.util.Collection, java.util.Map)
   */
  public Map<Integer,Set<String>> getUniqueValues(final Collection<Integer> tags,
      final Map<Integer,ConversionFailureException> failed)
      throws IOException,SQLException {
    final Map<Integer,String> constraints = Collections.emptyMap();
    return getUniqueValuesGiven(constraints, tags, failed);
  }

  /*
   * (non-Javadoc)
   * @see org.nrg.dcm.DicomMetadataStore#getUniqueValuesGiven(java.util.Map, java.util.Collection, java.util.Map)
   */
  public Map<Integer,Set<String>> getUniqueValuesGiven(Map<Integer,String> given,
      Collection<Integer> requested, Map<Integer,ConversionFailureException> failed)
      throws IOException,SQLException {
    if (requested.isEmpty()) {
      return Collections.emptyMap();
    }
    updateCache(requested, null);
    final StringBuilder sb = new StringBuilder("SELECT DISTINCT ");
    DicomUtils.join(sb, new Utils.Mapper<Integer,String>(requested) {
      public String of(final Integer tag) { return tagToCol.get(tag); }
    }, ",");
    sb.append(" FROM ").append(tableName);
    appendConstraints(sb, given);

    final Map<Integer,Set<String>> values = new TreeMap<Integer,Set<String>>();
    for (final int tag : requested) {
      values.put(tag, new LinkedHashSet<String>());
    }
    final Statement s = db.createStatement();
    try {
      final ResultSet rs = s.executeQuery(sb.toString());
      try {
        while (rs.next()) {
          int i = 0;
          for (final int tag : requested) {
            values.get(tag).add(rs.getString(++i));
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

  public Map<File,Map<Integer,String>> getValuesForFilesMatching(final Collection<Integer> tags,
      final Map<Integer,String> constraints)
      throws SQLException {
    // Make a local copy to protect against asynchronous changes
    final Collection<Integer> ts = Collections.unmodifiableCollection(new ArrayList<Integer>(tags));

    updateCache(ts, null);

    final StringBuilder sb = new StringBuilder("SELECT path");
    for (final Integer tag : ts) {
      sb.append(", ").append(tagToCol.get(tag));
    }
    sb.append(" FROM ").append(tableName);
    appendConstraints(sb, constraints);

    final Statement s = db.createStatement();
    try {
      final ResultSet rs = s.executeQuery(sb.toString());
      try {
        final Map<File,Map<Integer,String>> values = new LinkedHashMap<File,Map<Integer,String>>();
        while (rs.next()) {
          final Map<Integer,String> fvs = new LinkedHashMap<Integer,String>();
          values.put(new File(rs.getString(1)), fvs);
          int i = 2;
          for (final Integer tag : ts) {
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
  private StringBuilder appendConstraints(final StringBuilder sb, final Map<Integer,String> constraints) {
    if (!constraints.isEmpty()) {
      sb.append(" WHERE ");
      DicomUtils.join(sb, new Utils.Mapper<Map.Entry<Integer,String>,String>(constraints.entrySet()) {
        public String of(final Map.Entry<Integer,String> me) {
          return String.format("%s='%s'",
              tagToCol.get(me.getKey()), StringEscapeUtils.escapeSql(me.getValue()));
        }
      }, " AND ");
    }
    return sb;   
  }

  /**
   * Walks the given files to find DICOM files.
   * If a directory contains a DICOMDIR, we stop descending that way
   * and assume that the DICOMDIR catalogs all DICOM files.
   * @param dir root directory for search
   * @throws IOException
   */
  private synchronized void findDataFiles(final Iterable<File> infiles, final ProgressMonitorI pn)
  throws SQLException {
    final Set<File> directories = new LinkedHashSet<File>();
    int progress = 0;
    int maxprogress = 0;

    if (pn != null && infiles instanceof Collection<?>) {
      pn.setMinimum(0);
      pn.setMaximum(maxprogress += ((Collection<File>)infiles).size());
      pn.setProgress(progress);
      pn.setNote("Scanning directories...");    // TODO: localize
    }

    final Statement s = db.createStatement();
    try {
      for (final File file : infiles) {
        if (null != pn && pn.isCanceled()) {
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
          if (pn != null) {
            pn.setMaximum(++maxprogress);
          }
          roots.add(cfile);
        } else if (DICOMDIR.equals(cfile.getName())) {
          // If this is a DICOMDIR, it indexes lots of files.
          try {
            final DicomDirReader dcd = new DicomDirReader(cfile);
            try {
              final File dir = cfile.getParentFile();
              final Collection<File> fs = readFileSetRecords(dir, dcd, dcd.findFirstRootRecord());
              if (null != pn) {
                pn.setMaximum(maxprogress += fs.size());
              }
              progress = addAll(s, fs, pn, progress);
              roots.add(dir);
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
          if (null != pn) {
            pn.setMaximum(++maxprogress);
            pn.setProgress(++progress);
          }
          roots.add(cfile.getParentFile());
        }
      }

      // Walk through the given directories and all their subdirectories.
      // Because directories is a LinkedHashSet, the iterator is FIFO (like a Queue),
      // but add()ing a directory that's already present doesn't add a second instance.
      for (Iterator<File> di = directories.iterator(); di.hasNext(); ) {
        final File dir = di.next();
        di.remove();
        assert dir.isDirectory();
        try {
          assert dir.getPath().equals(dir.getCanonicalPath());  // we add only canonical paths
        } catch (IOException e) {
          logger.error("unable to test directory for canonical path", e);
        }

        if (null != pn) {
          if (pn.isCanceled()) {
            s.executeUpdate(ROLLBACK);
            return;
          }
          pn.setProgress(++progress);
          pn.setNote(dir.getPath());
        }

        boolean dirsAdded = false;

        final File dcmdir = new File(dir, DICOMDIR);
        if (dcmdir.exists()) {
          // If there's a DICOMDIR in this directory, assume that it indexes all files
          // in this directory and its subdirectories.
          try {
            final DicomDirReader dcd = new DicomDirReader(dcmdir);
            try {
              final Collection<File> fs = readFileSetRecords(dir, dcd, dcd.findFirstRootRecord());
              if (pn != null) {
                pn.setMaximum(maxprogress += fs.size());
              }
              progress = addAll(s, fs, pn, progress);
            } finally {
              dcd.close();
            }
          } catch (IOException e) {
            logger.info("DICOMDIR processing failed for " + dcmdir, e);
          }
        } else {
          for (final File file : dir.listFiles()) {
            try {
              final File cfile = file.getCanonicalFile();
              if (file.isDirectory()) {
                // Try not to follow symbolic links (this is an imperfect kludge)
                if (cfile.getPath().equals(file.getAbsolutePath())) {
                  directories.add(cfile);
                  if (null != pn) {
                    pn.setMaximum(++maxprogress);
                  }
                  dirsAdded = true;
                }
              } else {
                add(s, cfile);
              }
            } catch (IOException ignore) {
            } finally {
              if (pn != null) {
                pn.setProgress(++progress);
              }
            }
          }

          // If we've added any directories, need to rebuild the iterator.
          if (dirsAdded) {
            di = directories.iterator();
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
    final Map<String,String> assignments = new LinkedHashMap<String,String>();
    for (final Map.Entry<Integer,String> me : tagToCol.entrySet()) {
      try {
        final String v = dsa.get(me.getKey());
        if (null != v) {
          final String col = me.getValue();
          assignments.put(col, v);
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
    final List<File> files = new ArrayList<File>();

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

  private synchronized void updateCache(final Collection<Integer> tags, final ProgressMonitorI pm)
  throws SQLException {
    final SortedSet<Integer> newTags = new TreeSet<Integer>();
    for (final Integer tag : tags) {
      if (!tagToCol.containsKey(tag)) {
        newTags.add(tag);
      }
    }
    if (!newTags.isEmpty()) {
      addTableColumns(tags);
      recache(tags, pm);
    }
  }

  private String addTableColumn(final int tag)
  throws SQLException {
    final String col = makeColumnName(tag);
    final String old = tagToCol.put(tag, col);
    if (null == old) {
      final StringBuilder sb = new StringBuilder("ALTER TABLE ");
      sb.append(tableName).append(" ADD COLUMN ");
      sb.append(col).append(" VARCHAR(2048)");
      final Statement s = db.createStatement();
      try {
        s.executeUpdate(sb.toString());
        s.executeUpdate(COMMIT);
        return col;
      } finally {
        s.close();
      }
    } else {
      tagToCol.put(tag, old);
      return old;
    }
  }

  private void addTableColumns(final Iterable<Integer> tags)
  throws SQLException {
    for (final Iterator<Integer> ti = tags.iterator(); ti.hasNext(); ) {
      addTableColumn(ti.next());
    }
  }

  private String buildUpdateStatement(final String path, final DataSetAttrs dsa) {
    final List<String> assignments = new Utils.Mapper<Integer,String>(dsa.iterator()) {
      protected boolean filter(final Integer i) {
        return null != dsa.getString(i);
      }

      public String of(final Integer i) {
        return String.format("%s='%s'",
            tagToCol.get(i), StringEscapeUtils.escapeSql(dsa.getString(i)));
      }
    }.map();
    if (assignments.isEmpty()) {
      return null;
    } else {
      final StringBuilder sb = new StringBuilder("UPDATE ");
      sb.append(tableName).append(" SET ");
      DicomUtils.join(sb, assignments, ", ");
      sb.append(" WHERE path='");
      sb.append(StringEscapeUtils.escapeSql(path));
      sb.append("';");
      return sb.toString();
    }
  }


  /**
   * Recache the indicated tags for all files.  This is expensive.
   * @param tags
   * @param pm
   * @throws SQLException
   */
  private void recache(final Collection<Integer> tags, final ProgressMonitorI pm)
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
    final Map<String,Set<String>> tcmap = new LinkedHashMap<String,Set<String>>();
    while (rs.next()) {
      final String scuid = rs.getString(1);
      if (!tcmap.containsKey(scuid)) {
        tcmap.put(scuid, new LinkedHashSet<String>());
      }
      tcmap.get(scuid).add(rs.getString(2));
    }
    final List<TransferCapability> tcs = new ArrayList<TransferCapability>();
    for (Map.Entry<String,Set<String>> e : tcmap.entrySet()) {
      tcs.add(new TransferCapability(e.getKey(), e.getValue().toArray(new String[0]), role));
    }
    return tcs.toArray(new TransferCapability[0]);
  }


  private static String makeColumnName(final int tag) {
    return String.format("t%1$08x", tag);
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
