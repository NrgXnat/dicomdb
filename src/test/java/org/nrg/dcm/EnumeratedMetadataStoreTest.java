package org.nrg.dcm;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.taskdefs.Delete;
import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.net.TransferCapability;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nrg.attr.ConversionFailureException;

public class EnumeratedMetadataStoreTest {
  private static final File fsdir = new File(System.getProperty("sample.data.dir"));
  private static final String[] filenames = {
    "1.MR.head_DHead.4.3.20061214.091206.156000.0506717986.dcm.gz",
    "1.MR.head_DHead.4.11.20061214.091206.156000.8007818018.dcm.gz",
    "1.MR.head_DHead.4.12.20061214.091206.156000.6027118028.dcm.gz",
    "1.MR.head_DHead.5.130.20061214.091206.156000.3643619204.dcm.gz",
    "1.MR.head_DHead.5.131.20061214.091206.156000.9657019208.dcm.gz"
  };
  private static final String[] filenames_series_5 = {
    "1.MR.head_DHead.5.130.20061214.091206.156000.3643619204.dcm.gz",
    "1.MR.head_DHead.5.131.20061214.091206.156000.9657019208.dcm.gz"
  };
  private static final String[] otherFilenames = {
    "1.MR.head_DHead.6.130.20061214.091206.156000.8530419915.dcm.gz",
    "1.MR.head_DHead.6.140.20061214.091206.156000.9129119951.dcm.gz",
  };

  private static final Collection<Integer> TAGS =
    Collections.unmodifiableCollection(Arrays.asList(
        Tag.SeriesNumber,
        Tag.InstanceNumber,
        Tag.StudyInstanceUID,
        Tag.SeriesInstanceUID
    ));
  
  private Project project;
  private File tempdir;

  @Before
  public void setUp() throws IOException {
    final File temp = File.createTempFile("EnumeratedMetadataStore", "test").getCanonicalFile();
    temp.delete();
    temp.mkdirs();
    if (!temp.isDirectory()) {
      throw new IOException("Unable to create temporary directory " + temp);
    }

    assert null == project;
    project = new Project();
    project.setBaseDir(temp);

    final Copy copy = new Copy();
    copy.setProject(project);
    copy.setTodir(temp);
    for (final String name : filenames) {
      copy.setFile(new File(fsdir, name));
      copy.execute();
    }

    assert null == tempdir;
    tempdir = temp;
  }

  @After
  public void tearDown() {
    final Delete delete = new Delete();
    delete.setProject(project);
    delete.setDir(tempdir);
    delete.execute();
    tempdir.delete();
    tempdir = null;
    project = null;
  }

  @Test
  public void testEnumeratedMetadataStoreCollectionOfFileIterableOfIntegerMapOfStringStringProgressMonitorI()
  throws IOException,SQLException {
    // TODO: test options, progress monitor
    final Map<String,String> options = Collections.emptyMap();
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
        TAGS, options, null);
    assertEquals(filenames.length, store.getSize());
  }

  @Test
  public void testEnumeratedMetadataStoreCollectionOfFileIterableOfInteger()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());
  }

  @Test
  public void testAddFileDicomObject() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());

    final File f = new File(fsdir, otherFilenames[0]);
    final DicomObject o = DicomUtils.read(f, Math.max(Tag.StudyInstanceUID, Tag.SeriesInstanceUID));
    store.add(f, o);
    assertEquals(filenames.length + 1, store.getSize());
    assertTrue(store.getDataFiles().contains(f));
  }

  @Test
  public void testAddIterableOfFileProgressMonitorI()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());

    // TODO: actually test the progress monitor
    store.add(new Utils.Mapper<String,File>(Arrays.asList(otherFilenames)) {
      public File of(final String name) { return new File(fsdir, name); }
    }, null);
    assertEquals(filenames.length + otherFilenames.length, store.getSize());
  }

  @Test
  public void testAddIterableOfFile()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());

    store.add(new Utils.Mapper<String,File>(Arrays.asList(otherFilenames)) {
      public File of(final String name) { return new File(fsdir, name); }
    });
    assertEquals(filenames.length + otherFilenames.length, store.getSize());
  }


  @Test
  public void testDispose() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());

    store.dispose();
    try {
      store.getSize();
      fail("Expected getSize() request to fail because underlying database is closed");
    } catch (SQLException ok) {}
  }

  @Test
  public void testRemoveMapOfIntegerString() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());

    store.add(new Utils.Mapper<String,File>(Arrays.asList(otherFilenames)) {
      public File of(final String name) { return new File(fsdir, name); }
    });
    assertEquals(filenames.length + otherFilenames.length, store.getSize());

    store.remove(Collections.singletonMap(Tag.SeriesNumber, "4"));
    assertEquals(otherFilenames.length + filenames_series_5.length, store.getSize());
  }

  @Test
  public void testRemoveIterableOfFile() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());

    store.add(new Utils.Mapper<String,File>(Arrays.asList(otherFilenames)) {
      public File of(final String name) { return new File(fsdir, name); }
    });
    assertEquals(filenames.length + otherFilenames.length, store.getSize());

    final Collection<File> files = new Utils.Mapper<String,File>(Arrays.asList(filenames)) {
      public File of(final String name) { return new File(tempdir, name); }
    }.map();
    store.remove(files);
    assertEquals(otherFilenames.length, store.getSize());
  }

  @Test
  public void testGetDataFiles() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Set<File> files = store.getDataFiles();
    assertEquals(filenames.length, files.size());
    for (final String name : filenames) {
      assertTrue(files.contains(new File(tempdir, name).getCanonicalFile()));
    }
  }

  @Test
  public void testGetFilesForValues() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Map<Integer,ConversionFailureException> failures = new LinkedHashMap<Integer,ConversionFailureException>();
    final Set<File> matches = store.getFilesForValues(Collections.singletonMap(Tag.SeriesNumber, "5"), failures);
    assertTrue(failures.isEmpty());
    assertEquals(filenames_series_5.length, matches.size());
    for (final String name : filenames_series_5) {
      assertTrue(matches.contains(new File(tempdir, name).getCanonicalFile()));
    }
  }

  @Test
  public void testGetSize() throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    assertEquals(filenames.length, store.getSize());
  }

  @Test
  public void testGetTransferCapabilitiesStringMapOfIntegerString()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Map<Integer,String> nullConstraints = Collections.emptyMap();
    final TransferCapability tcs[] = store.getTransferCapabilities("SCP", nullConstraints);
    assertEquals(1, tcs.length);
  }

  @Test
  public void testGetTransferCapabilitiesStringIterableOfFile()
  throws IOException,SQLException {
    final EnumeratedMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final TransferCapability tcs[] = store.getTransferCapabilities("SCP", store.getDataFiles());
    assertEquals(1, tcs.length);
  }

  @Test
  public void testGetUniqueCombinations()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Map<Integer,ConversionFailureException> failures = new LinkedHashMap<Integer,ConversionFailureException>();
    final Set<Map<Integer,String>> combs = store.getUniqueCombinations(Arrays.asList(Tag.SeriesNumber, Tag.InstanceNumber), failures);
    assertTrue(failures.isEmpty());
    assertEquals(filenames.length, combs.size());
    
    final Set<Map<Integer,String>> combs2 = store.getUniqueCombinations(Collections.singleton(Tag.SeriesNumber), failures);
    assertTrue(failures.isEmpty());
    assertEquals(2, combs2.size());
  }

  @Test
  public void testGetUniqueCombinationsGivenValues()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Map<Integer,ConversionFailureException> failures = new LinkedHashMap<Integer,ConversionFailureException>();
    final Set<Map<Integer,String>> combs = store.getUniqueCombinationsGivenValues(
        Collections.singletonMap(Tag.SeriesNumber, "5"),
        Arrays.asList(Tag.InstanceNumber), failures);
    assertTrue(failures.isEmpty());
    assertEquals(filenames_series_5.length, combs.size());
  }

  @Test
  public void testGetUniqueValuesInt()
  throws IOException,SQLException,ConversionFailureException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Set<String> values = store.getUniqueValues(Tag.SeriesNumber);
    assertEquals(2, values.size());
    assertTrue(values.contains("4"));
    assertTrue(values.contains("5"));
    assertFalse(values.contains("6"));
  }

  @Test
  public void testGetUniqueValuesCollectionOfIntegerMapOfIntegerConversionFailureException()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Map<Integer,ConversionFailureException> failures = new LinkedHashMap<Integer,ConversionFailureException>();
    final Map<Integer,Set<String>> values = store.getUniqueValues(TAGS, failures);
    assertTrue(failures.isEmpty());
    assertEquals(TAGS.size(), values.size());
    assertEquals(1, values.get(Tag.StudyInstanceUID).size());
    assertEquals(2, values.get(Tag.SeriesInstanceUID).size());
    assertEquals(filenames.length, values.get(Tag.InstanceNumber).size());
  }

  @Test
  public void testGetValuesForFilesMatching()
  throws IOException,SQLException {
    final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir), TAGS);
    final Map<Integer,ConversionFailureException> failures = new LinkedHashMap<Integer,ConversionFailureException>();
    final Map<File,Map<Integer,String>> values = store.getValuesForFilesMatching(
        Arrays.asList(Tag.SeriesInstanceUID, Tag.InstanceNumber), Collections.singletonMap(Tag.SeriesNumber, "5"));
    assertTrue(failures.isEmpty());
    assertEquals(filenames_series_5.length, values.size());
    for (final String name : filenames_series_5) {
      assertTrue(values.containsKey(new File(tempdir, name).getCanonicalFile()));
    }
    final Set<String> seriesUIDs = new LinkedHashSet<String>();
    final Set<String> instanceNumbers = new LinkedHashSet<String>();
    for (final Map.Entry<File,Map<Integer,String>> me : values.entrySet()) {
      seriesUIDs.add(me.getValue().get(Tag.SeriesInstanceUID));
      instanceNumbers.add(me.getValue().get(Tag.InstanceNumber));
    }
    assertEquals(1, seriesUIDs.size());
    assertEquals(filenames_series_5.length, instanceNumbers.size());
  }
}
