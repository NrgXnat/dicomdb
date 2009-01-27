/**
 * $Id: FileSetTest.java,v 1.9 2008/01/14 17:08:08 karchie Exp $
 * Copyright (c) 2006 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;


import static org.junit.Assert.*;

import org.junit.Test;

import org.nrg.dcm.FileSet;
import org.nrg.dcm.DirectoryRecord;

import org.nrg.attr.ConversionFailureException;

import org.apache.log4j.Logger;
import org.dcm4che2.data.Tag;

public class FileSetTest {
  // These parameters are all dependent on a specific fileset I use for testing.
  final static private File dir = new File(System.getProperty("sample.data.dir"));
  final static private int numImageFiles = 528;
  final static private int numSequences = 2;
  final static private int numSeries = 3;
  final static private int numReferringPhys = 1;
  final static private String aSequenceName = "*tfl3d1_ns";
  final static private int numInASequence = 352;
  final static private int numSeriesInASequence = 2;
  final static private String oneSeriesInASequence = "4";
  final static private int numInOneSeriesInASequence = 176;
  final static private String modelName = "TrioTim";
  final static private String aSeriesNumber = "5";
  final static private int numInASequenceSeries = 176;

  private static FileSet dds;
  private final static File file1;
  private final static File file2;
  private final static File file3;

  static {
    org.apache.log4j.BasicConfigurator.configure();
    org.apache.log4j.Logger.getLogger("org.dcm4che2").setLevel(org.apache.log4j.Level.WARN);
    org.apache.log4j.Logger.getLogger("org.nrg.dcm").setLevel(org.apache.log4j.Level.TRACE);
    try {
      dds = new FileSet(dir);
    } catch (IOException e) {
      fail("unable to load FileSet " + dir + " : " + e.getMessage());
      throw new RuntimeException("fail failed?");
    }
    if (dds == null)
      fail("unable to load FileSet " + dir);

    try {
      file1 = new File(dir, "1.MR.head_DHead.4.3.20061214.091206.156000.0506717986.dcm.gz").getCanonicalFile();
      file2 = new File(dir, "1.MR.head_DHead.4.11.20061214.091206.156000.8007818018.dcm.gz").getCanonicalFile();
      file3 = new File(dir, "1.MR.head_DHead.4.12.20061214.091206.156000.6027118028.dcm.gz").getCanonicalFile();
    } catch (IOException e) {
      fail("unable to get canonical test files: " + e.getMessage());
      throw new RuntimeException("fail failed?");
    }
  }

  private final Logger logger = Logger.getLogger(FileSetTest.class);

  @Test
  public final void testEquals() {
    assertTrue(dds.equals(dds));
    FileSet mydds = null;
    assertFalse(dds.equals(mydds));
    try {
      mydds = new FileSet(dir);
    } catch (IOException e) {
      fail(e.getMessage());
      return;
    }
    assertTrue(dds.equals(mydds));
    assertTrue(mydds.equals(dds));
    mydds.dispose();
  }

  @Test
  public final void testFileSet() {
    try {
      FileSet mydds = new FileSet(dir);
      assertNotNull(mydds);
      mydds.dispose();
    }
    catch (IOException e) {
      fail(e.getMessage());
    }
  }

  static public class Patient extends DirectoryRecord {
    private static Set<Patient> all = new HashSet<Patient>();
    private static int count = 0;
    public Patient(final DirectoryRecord upper, final Map<Integer,String> vals) {
      super(DirectoryRecord.Template.PATIENT, upper, vals);
      if (all.add(this))
        count++;
    }
    public static int getCount() { return count; }
  }

  static public class Study extends DirectoryRecord {
    private static Set<Study> all = new HashSet<Study>();
    private static int count = 0;
    public Study(final DirectoryRecord upper, final Map<Integer,String> vals) {
      super(DirectoryRecord.Template.STUDY, upper, vals);
      if (all.add(this))
        count++;
    }
    public static int getCount() { return count; }
  }

  static public class Series extends DirectoryRecord {
    private static Set<Series> all = new HashSet<Series>();
    private static int count = 0;
    public Series(final DirectoryRecord upper, final Map<Integer,String> vals) {
      super(DirectoryRecord.Template.SERIES, upper, vals);
      if (all.add(this))
        count++;
    }
    public static int getCount() { return count; }
  }

  static public class Instance extends DirectoryRecord {
    private static Set<Instance> all = new HashSet<Instance>();
    private static int count = 0;
    public Instance(final DirectoryRecord upper, final Map<Integer,String> vals) {
      super(DirectoryRecord.Template.INSTANCE, upper, vals);
      if (all.add(this))
        count++;
    }
    public static int getCount() { return count; }
    public File getFile() { return new File(getValue(Tag.ReferencedFileID)); }
    @Override
    public String toString() {
      return super.toString() + " : " + getFile().getPath();
    }
  }


  @Test
  public final void testFileSetWithRecordConstructors() {
    try {
      FileSet mydds = new FileSet(dir, null);
      assertNotNull(mydds);
      assertNull(mydds.getPatientDirRecords());
      mydds.dispose();
    } catch (IOException e) {
      fail(e.getMessage());
    }

    DirectoryRecord.Factory factory = new DirectoryRecord.Factory() {
      public DirectoryRecord newInstance(DirectoryRecord.Type type, DirectoryRecord upper, final Map<Integer,String> vals) {
        if (type == DirectoryRecord.Type.INSTANCE) return new Instance(upper, vals);
        if (type == DirectoryRecord.Type.SERIES) return new Series(upper, vals);
        if (type == DirectoryRecord.Type.STUDY) return new Study(upper, vals);
        if (type == DirectoryRecord.Type.PATIENT) return new Patient(upper, vals);
        throw new IllegalArgumentException("invalid DirectoryRecord type");
      }
      public Collection<Integer> getSelectionKeys(DirectoryRecord.Type type) {
        return DirectoryRecord.getDefaultFactory().getSelectionKeys(type);
      }
    };

    try {
      FileSet mydds = new FileSet(dir, new HashMap<String,String>(), factory);
      assertNotNull(mydds);

      assertEquals(1, Patient.getCount());
      assertEquals(1, Study.getCount());
      assertEquals(numSeries, Series.getCount());
      assertEquals(numImageFiles, Instance.getCount());

      Set<DirectoryRecord> patients = mydds.getPatientDirRecords();
      assertEquals(1, patients.size());
      DirectoryRecord patient = patients.iterator().next();
      assertNotNull(patient);
      assertEquals(DirectoryRecord.Type.PATIENT, patient.getType());
      assertNull(patient.getUpper());
      assertEquals(1, patient.getLower().size());

      DirectoryRecord study = patient.getLower().iterator().next();
      assertEquals(DirectoryRecord.Type.STUDY, study.getType());
      assertTrue(study instanceof Study);
      assertEquals(patient, study.getUpper());

      DirectoryRecord series = study.getLower().iterator().next();
      assertEquals(DirectoryRecord.Type.SERIES, series.getType());
      assertTrue(series instanceof Series);
      assertEquals(study, series.getUpper());

      DirectoryRecord instancer = series.getLower().iterator().next();
      assertTrue(instancer instanceof Instance);
      Instance instance = (Instance) instancer;
      assertEquals(DirectoryRecord.Type.INSTANCE, instance.getType());
      assertEquals(0, instance.getLower().size());
      assertNotNull(instance.getFile());
      assertTrue(mydds.getDataFiles().contains(instance.getFile()));

      mydds.dispose();
    } catch (IOException e) {
      fail(e.getMessage());
    }

  }


  @Test
  public final void testGetDataFiles() {
    Set<File> files = dds.getDataFiles();
    assertEquals(numImageFiles, files.size());
  }

  @Test
  public final void testGetFilesForValues() {
    logger.trace("entering testGetFilesForValues()");
    try {
      if (dds != null) dds.dispose();
      dds = new FileSet(dir);	// make sure we have clean cache
      assertEquals(numImageFiles, dds.size());

      final Map<Integer,String> attrValues = new HashMap<Integer,String>();

      Set<File> files = dds.getFilesForValues(attrValues);
      assertEquals(numImageFiles, files.size());

      attrValues.put(Tag.SequenceName, aSequenceName);
      files = dds.getFilesForValues(attrValues);
      assertEquals(numInASequence, files.size());

      attrValues.put(Tag.ManufacturerModelName, modelName);
      files = dds.getFilesForValues(attrValues);
      assertEquals(numInASequence, files.size());

      attrValues.put(Tag.SeriesNumber, aSeriesNumber);
      files = dds.getFilesForValues(attrValues);
      assertEquals(numInASequenceSeries, files.size());

      // Now make sure that it works with cached values
      dds.getUniqueValues(Tag.SequenceName);
      dds.getUniqueValues(Tag.SeriesNumber);
      files = dds.getFilesForValues(attrValues);
      assertEquals(numInASequenceSeries, files.size());
    } catch (IOException e) {
      fail(e.getMessage());			
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    } finally {
      logger.trace("exiting testGetFilesForValues()");
    }
  }

  @Test
  public final void testGetUniqueCombinations() {
    Set<Integer> tags = new HashSet<Integer>();
    Set<Map<Integer,String>> combs = new HashSet<Map<Integer,String>>();
    try {
      combs = dds.getUniqueCombinations(tags);
      fail("getUniqueCombinations() must fail assertion when tags set is empty");
    } catch (Throwable e) {
      assertTrue(e instanceof AssertionError);
    }

    tags.add(Tag.SequenceName);
    try {
      combs = dds.getUniqueCombinations(tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numSequences, combs.size());

    tags.add(Tag.SeriesNumber);
    try {
      combs = dds.getUniqueCombinations(tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numSeries, combs.size());

    tags.add(Tag.OperatorName);
    try {
      combs = dds.getUniqueCombinations(tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numSeries, combs.size());
  }

  @Test
  public final void testGetUniqueCombinationsGivenValues() {
    Map<Integer,String> given = new HashMap<Integer,String>();
    Set<Integer> tags = new HashSet<Integer>();
    Set<Map<Integer,String>> combs = new HashSet<Map<Integer,String>>();

    // empty given and tags
    try {
      combs = dds.getUniqueCombinationsGivenValues(given, tags);
      fail("getUniqueCombinations() must throw AssertionException() when tags set is empty");
    } catch (Throwable e) {
      assertTrue(e instanceof AssertionError);
    }

    // empty given, nonempty tags
    tags.add(Tag.SequenceName);
    try {
      combs = dds.getUniqueCombinationsGivenValues(given, tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numSequences, combs.size());

    // Adding up the number of files per value over all values should
    // give us the total file count.
    int filesCount = 0;
    for (Map<Integer,String> comb : combs) {
      assertEquals(1, comb.size());	// we only asked for one value
      try {
        filesCount += dds.getFilesForValues(comb).size();
      } catch (Exception e) {
        fail(e.getMessage());
      }
    }
    assertEquals(numImageFiles, filesCount);

    // one given, one tag
    given = new HashMap<Integer,String>();
    given.put(Tag.SequenceName, aSequenceName);
    tags = new HashSet<Integer>();
    tags.add(Tag.SeriesNumber);

    try {
      combs = dds.getUniqueCombinationsGivenValues(given,tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numSeriesInASequence, combs.size());

    // multiple given, one tag
    given.put(Tag.SeriesNumber, oneSeriesInASequence);
    tags = new HashSet<Integer>();
    tags.add(Tag.InstanceNumber);

    // this should give us one combination, (sequence series instance),
    // for each file in the sequence.
    try {
      combs = dds.getUniqueCombinationsGivenValues(given,tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numInOneSeriesInASequence, combs.size());

    // multiple given, multiple tags
    tags.add(Tag.AcquisitionTime);

    // this should give us one combination, (sequence series instance time),
    // for each file in the sequence.
    try {
      combs = dds.getUniqueCombinationsGivenValues(given,tags);
    } catch (IOException e) {
      fail(e.getMessage());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
    assertEquals(numInOneSeriesInASequence, combs.size());
  }

  @Test
  public final void testGetUniqueValuesFromFiles() {
    Set<File> files = new HashSet<File>();
    Set<Integer> tags = new HashSet<Integer>();
    Map<Integer,Set<String>> result;

    try {
      result = dds.getUniqueValuesFromFiles(files, tags);
      assertEquals(0, result.size());

      files.add(file1);
      result = dds.getUniqueValuesFromFiles(files, tags);
      assertEquals(0, result.size());

      tags.add(Tag.InstanceNumber);
      tags.add(Tag.SOPInstanceUID);
      result = dds.getUniqueValuesFromFiles(files, tags);
      assertEquals(2, result.size());
      for (int tag : result.keySet())
        assertEquals(1, result.get(tag).size());

      files.add(file2);
      files.add(file3);
      result = dds.getUniqueValuesFromFiles(files, tags);
      assertEquals(2, result.size());
      for (int tag : result.keySet())
        assertEquals(3, result.get(tag).size());

      tags.clear();
      tags.add(Tag.SeriesInstanceUID);
      tags.add(Tag.SeriesNumber);
      tags.add(Tag.PatientName);
      result = dds.getUniqueValuesFromFiles(files, tags);
      assertEquals(3, result.size());
      for (int tag : result.keySet())
        assertEquals(1, result.get(tag).size());
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    } catch (IOException e) {
      fail(e.getMessage());
    }
  }


  @Test
  public final void testGetUniqueValuesGivenValues() {
    Map<Integer,String> given = new HashMap<Integer,String>();
    Set<Integer> tags = new HashSet<Integer>();
    Map<Integer,Set<String>> result;

    try {
      result = dds.getUniqueValuesGivenValues(given,tags);
      assertEquals(0, result.size());

      tags.add(Tag.SequenceName);
      result = dds.getUniqueValuesGivenValues(given,tags);
      assertEquals(1, result.size());
      assertEquals(numSequences, result.get(Tag.SequenceName).size());

      given.put(Tag.SequenceName, aSequenceName);
      tags.add(Tag.SeriesNumber);
      result = dds.getUniqueValuesGivenValues(given,tags);
      assertEquals(2, result.size());
      assertEquals(1, result.get(Tag.SequenceName).size());
      assertEquals(numSeriesInASequence, result.get(Tag.SeriesNumber).size());

      given.put(Tag.SeriesNumber, aSeriesNumber);
      tags.add(Tag.ImagePositionPatient);
      result = dds.getUniqueValuesGivenValues(given,tags);
      assertEquals(3, result.size());
      assertEquals(numInASequenceSeries, result.get(Tag.ImagePositionPatient).size());
    } catch (IOException e) {
      fail(e.getMessage());
    }
    catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
  }

  @Test
  public final void testGetUniqueValuesInt() {
    Set<String> values = null;
    try {
      values = dds.getUniqueValues(Tag.SequenceName);
    }
    catch (IOException e) {
      fail(e.getMessage());
      return;
    }
    catch (ConversionFailureException e) {
      fail(e.getMessage());
      return;
    }

    assertNotNull(values);
    assertEquals(numSequences, values.size());
  }

  @Test
  public final void testGetUniqueValuesSetOfInteger() {
    Map<Integer,Set<String>> values = null;
    try {
      Set<Integer> tags = new HashSet<Integer>();
      tags.add(Tag.SOPInstanceUID);
      tags.add(Tag.ReferringPhysicianName);
      tags.add(Tag.SeriesNumber);
      values = dds.getUniqueValues(tags);
    }
    catch (IOException e) {
      fail(e.getMessage());
      return;
    }
    catch (ConversionFailureException e) {
      fail(e.getMessage());
      return;
    }

    assertNotNull(values);
    assertNotNull(values.get(Tag.SOPInstanceUID));
    assertEquals(numImageFiles, values.get(Tag.SOPInstanceUID).size());
    assertNotNull(values.get(Tag.ReferringPhysicianName));
    assertEquals(numReferringPhys, values.get(Tag.ReferringPhysicianName).size());
    assertNotNull(values.get(Tag.SeriesNumber));
    assertEquals(numSeries, values.get(Tag.SeriesNumber).size());

    // didn't ask for this info
    assertNull(values.get(Tag.ImageType));
  }
}
