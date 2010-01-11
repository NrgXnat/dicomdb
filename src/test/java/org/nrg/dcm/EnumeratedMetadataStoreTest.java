package org.nrg.dcm;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;

import org.apache.tools.ant.Project;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.taskdefs.Delete;
import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class EnumeratedMetadataStoreTest {
	private static final File fsdir = new File(System.getProperty("sample.data.dir"));
	private static String[] filenames = {
	    "1.MR.head_DHead.4.3.20061214.091206.156000.0506717986.dcm.gz",
	    "1.MR.head_DHead.4.11.20061214.091206.156000.8007818018.dcm.gz",
	    "1.MR.head_DHead.4.12.20061214.091206.156000.6027118028.dcm.gz"
	};
	private static String[] otherFilenames = {
		"1.MR.head_DHead.5.130.20061214.091206.156000.3643619204.dcm.gz",
		"1.MR.head_DHead.6.140.20061214.091206.156000.9129119951.dcm.gz",
	};
	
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
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID), options, null);
		assertEquals(filenames.length, store.getSize());
	}

	@Test
	public void testEnumeratedMetadataStoreCollectionOfFileIterableOfInteger()
	throws IOException,SQLException {
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID)); 
		assertEquals(filenames.length, store.getSize());
	}

	@Test
	public void testAddFileDicomObject() throws IOException,SQLException {
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID)); 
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
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID)); 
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
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID)); 
		assertEquals(filenames.length, store.getSize());

		store.add(new Utils.Mapper<String,File>(Arrays.asList(otherFilenames)) {
			public File of(final String name) { return new File(fsdir, name); }
		});
		assertEquals(filenames.length + otherFilenames.length, store.getSize());
	}


	@Test
	public void testDispose() throws IOException,SQLException {
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID)); 
		assertEquals(filenames.length, store.getSize());

		store.dispose();
		try {
			store.getSize();
			fail("Expected getSize() request to fail because underlying database is closed");
		} catch (SQLException ok) {}
	}

	@Test
	public void testRemoveMapOfIntegerString() throws IOException,SQLException {
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID, Tag.SeriesNumber)); 
		assertEquals(filenames.length, store.getSize());

		store.add(new Utils.Mapper<String,File>(Arrays.asList(otherFilenames)) {
			public File of(final String name) { return new File(fsdir, name); }
		});
		assertEquals(filenames.length + otherFilenames.length, store.getSize());
		
		store.remove(Collections.singletonMap(Tag.SeriesNumber, "4"));
		assertEquals(otherFilenames.length, store.getSize());
	}

	@Test
	public void testRemoveIterableOfFile() throws IOException,SQLException {
		final DicomMetadataStore store = new EnumeratedMetadataStore(Collections.singleton(tempdir),
				Arrays.asList(Tag.StudyInstanceUID, Tag.SeriesInstanceUID)); 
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
	public void testGetDataFiles() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetFilesForValues() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetSize() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetTransferCapabilitiesStringMapOfIntegerString() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetTransferCapabilitiesStringIterableOfFile() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetUniqueCombinations() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetUniqueCombinationsGivenValues() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetUniqueValuesInt() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetUniqueValuesCollectionOfIntegerMapOfIntegerConversionFailureException() {
		fail("Not yet implemented");
	}

	@Test
	public void testGetValuesForFilesMatching() {
		fail("Not yet implemented");
	}

}
