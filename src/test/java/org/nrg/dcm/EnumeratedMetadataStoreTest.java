package org.nrg.dcm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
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
import org.nrg.util.FileURIOpener;

import com.google.common.base.Function;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.SetMultimap;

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

	private static final DicomAttributeIndex SERIES_NUMBER = new FixedDicomAttributeIndex(Tag.SeriesNumber);
	private static final DicomAttributeIndex INSTANCE_NUMBER = new FixedDicomAttributeIndex(Tag.InstanceNumber);
	private static final DicomAttributeIndex STUDY_INSTANCE_UID = new FixedDicomAttributeIndex(Tag.StudyInstanceUID);
	private static final DicomAttributeIndex SERIES_INSTANCE_UID = new FixedDicomAttributeIndex(Tag.SeriesInstanceUID);

	private static final Collection<DicomAttributeIndex> TAGS =
		ImmutableList.of(SERIES_NUMBER, INSTANCE_NUMBER, STUDY_INSTANCE_UID, SERIES_INSTANCE_UID);

	private Project project;
	private File tempdir;
	private List<URI> resources, otherResources;

	private static URI toURI(final File f) {
	    try {
	        return new URI(f.getPath());
	    } catch (URISyntaxException e) {
	        return f.toURI();
	    }
	}
	
	private static URI toURI(final File dir, final String name) {
	    return toURI(new File(dir, name));
	}
	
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

		resources = Lists.transform(Arrays.asList(filenames), new Function<String,URI>() {
			public URI apply(final String name) { return toURI(temp, name); }
		});
		otherResources = Lists.transform(Arrays.asList(otherFilenames), new Function<String,URI>() {
			public URI apply(final String name) { return toURI(fsdir, name); }
		});		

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
	public void testAddFileDicomObject() throws IOException,SQLException {
		final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
		assertEquals(0, store.getSize());

		final File f = new File(fsdir, otherFilenames[0]);
		final URI uri = toURI(f);
		final DicomObject o = DicomUtils.read(f, Math.max(Tag.StudyInstanceUID, Tag.SeriesInstanceUID));
		store.add(uri, o);
		assertEquals(1, store.getSize());
		assertTrue(store.getResources().contains(uri));
	}

	@Test
	public void testAddIterableOfFileProgressMonitorI()
	throws IOException,SQLException {
	    final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
	    assertEquals(0, store.getSize());
	    
	    store.add(otherResources);         // TODO: actually test the progress monitor
	    assertEquals(otherFilenames.length, store.getSize());
	}

	@Test
	public void testAddIterableOfFile()
    throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        
        store.add(otherResources);         // TODO: actually test the progress monitor
        assertEquals(otherFilenames.length, store.getSize());
	}


	@Test(expected=SQLException.class)
	public void testClose() throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());

		store.close();
		store.getSize();
	}

	@Test
	public void testRemoveMapOfIntegerString() throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
		assertEquals(filenames.length, store.getSize());

		store.add(otherResources);
		assertEquals(filenames.length + otherFilenames.length, store.getSize());

		store.remove(Collections.singletonMap(SERIES_NUMBER, "4"));
		assertEquals(otherFilenames.length + filenames_series_5.length, store.getSize());
	}

	@Test
	public void testRemoveIterableOfFile() throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());

		store.add(otherResources);
		assertEquals(filenames.length + otherFilenames.length, store.getSize());

		store.remove(resources);
		assertEquals(otherFilenames.length, store.getSize());
	}
	
	public void testRemovableEmptyFileIterable() throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
        
        store.remove(Collections.<URI>emptySet());
        assertEquals(filenames.length, store.getSize());
	}

	@Test
	public void testGetDataFiles() throws IOException,SQLException,URISyntaxException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(new URI(tempdir.getPath())));
        assertEquals(filenames.length, store.getSize());
		final Set<URI> files = store.getResources();
		assertEquals(filenames.length, files.size());
		for (final String name : filenames) {
			assertTrue(files.contains(toURI(tempdir, name)));
		}
	}

	@Test
	public void testGetFilesForValues() throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Map<DicomAttributeIndex,ConversionFailureException> failures = Maps.newLinkedHashMap();
		final Set<URI> matches = store.getResourcesForValues(Collections.singletonMap(SERIES_NUMBER, "5"), failures);
		assertTrue(failures.isEmpty());
		assertEquals(filenames_series_5.length, matches.size());
		for (final String name : filenames_series_5) {
			assertTrue(matches.contains(toURI(tempdir, name)));
		}
	}

	@Test
	public void testGetSize() throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
	}

	@Test
	public void testGetTransferCapabilitiesStringMapOfIntegerString()
	throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Map<DicomAttributeIndex,String> nullConstraints = Collections.emptyMap();
		final TransferCapability tcs[] = store.getTransferCapabilities("SCP", nullConstraints);
		assertEquals(1, tcs.length);
	}

	@Test
	public void testGetTransferCapabilitiesStringIterableOfFile()
	throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final TransferCapability tcs[] = store.getTransferCapabilities("SCP", store.getResources());
		assertEquals(1, tcs.length);
	}

	@Test
	public void testGetUniqueCombinations()
	throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Map<DicomAttributeIndex,ConversionFailureException> failures = Maps.newLinkedHashMap();
		final Set<Map<DicomAttributeIndex,String>> combs = store.getUniqueCombinations(Arrays.asList(SERIES_NUMBER, INSTANCE_NUMBER), failures);
		assertTrue(failures.isEmpty());
		assertEquals(filenames.length, combs.size());

		final Set<Map<DicomAttributeIndex,String>> combs2 = store.getUniqueCombinations(Arrays.asList(SERIES_NUMBER), failures);
		assertTrue(failures.isEmpty());
		assertEquals(2, combs2.size());
	}

	@Test
	public void testGetUniqueCombinationsGivenValues()
	throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Map<DicomAttributeIndex,ConversionFailureException> failures = Maps.newLinkedHashMap();
		final Set<Map<DicomAttributeIndex,String>> combs = store.getUniqueCombinationsGivenValues(
				Collections.singletonMap(SERIES_NUMBER, "5"),
				Arrays.asList(INSTANCE_NUMBER), failures);
		assertTrue(failures.isEmpty());
		assertEquals(filenames_series_5.length, combs.size());
	}

	@Test
	public void testGetUniqueValuesInt()
	throws IOException,SQLException,ConversionFailureException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Set<String> values = store.getUniqueValues(SERIES_NUMBER);
		assertEquals(2, values.size());
		assertTrue(values.contains("4"));
		assertTrue(values.contains("5"));
		assertFalse(values.contains("6"));
	}

	@Test
	public void testGetUniqueValuesCollectionOfIntegerMapOfIntegerConversionFailureException()
	throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Map<DicomAttributeIndex,ConversionFailureException> failures = Maps.newLinkedHashMap();
		final SetMultimap<DicomAttributeIndex,String> values = store.getUniqueValues(TAGS, failures);
		assertTrue(failures.isEmpty());
		assertEquals(TAGS.size(), values.keySet().size());
		assertEquals(1, values.get(STUDY_INSTANCE_UID).size());
		assertEquals(2, values.get(SERIES_INSTANCE_UID).size());
		assertEquals(filenames.length, values.get(INSTANCE_NUMBER).size());
	}

	@Test
	public void testGetValuesForFilesMatching()
	throws IOException,SQLException {
        final DicomMetadataStore store = EnumeratedMetadataStore.createHSQLDBBacked(TAGS, FileURIOpener.getInstance());
        assertEquals(0, store.getSize());
        store.add(Arrays.asList(toURI(tempdir)));
        assertEquals(filenames.length, store.getSize());
		final Map<DicomAttributeIndex,ConversionFailureException> failures = Maps.newLinkedHashMap();
		final Map<URI,Map<DicomAttributeIndex,String>> values = store.getValuesForResourcesMatching(
				Arrays.asList(SERIES_INSTANCE_UID, INSTANCE_NUMBER), Collections.singletonMap(SERIES_NUMBER, "5"));
		assertTrue(failures.isEmpty());
		assertEquals(filenames_series_5.length, values.size());
		for (final String name : filenames_series_5) {
			assertTrue(values.containsKey(toURI(tempdir, name)));
		}
		final Set<String> seriesUIDs = new LinkedHashSet<String>();
		final Set<String> instanceNumbers = new LinkedHashSet<String>();
		for (final Map.Entry<URI,Map<DicomAttributeIndex,String>> me : values.entrySet()) {
			seriesUIDs.add(me.getValue().get(SERIES_INSTANCE_UID));
			instanceNumbers.add(me.getValue().get(INSTANCE_NUMBER));
		}
		assertEquals(1, seriesUIDs.size());
		assertEquals(filenames_series_5.length, instanceNumbers.size());
	}
}
