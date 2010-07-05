/**
 * Copyright (c) 2006-2010 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;

import org.dcm4che2.data.Tag;

import org.nrg.attr.ConversionFailureException;
import org.nrg.attr.ExtAttrDef;
import org.nrg.attr.ExtAttrException;
import org.nrg.dcm.TestAttrDef;
import org.nrg.attr.ExtAttrValue;
import org.nrg.dcm.AttrAdapter;

import static org.junit.Assert.*;

import org.junit.Test;

import com.google.common.collect.Maps;


@SuppressWarnings("unchecked")
public class AttrAdapterTest {
	// Uses sample data available here:
	// http://nrg.wustl.edu/projects/DICOM/sample1.zip
	final static private File fsdir = new File(System.getProperty("sample.data.dir"));
	final static String[] filenames = {
		"1.MR.head_DHead.4.3.20061214.091206.156000.0506717986.dcm.gz",
		"1.MR.head_DHead.4.11.20061214.091206.156000.8007818018.dcm.gz",
		"1.MR.head_DHead.4.12.20061214.091206.156000.6027118028.dcm.gz"
	};
	final static DicomMetadataStore fs;
	final static DicomAttributeIndex STUDY_DATE = new FixedDicomAttributeIndex(Tag.StudyDate);
	final static DicomAttributeIndex STUDY_TIME = new FixedDicomAttributeIndex(Tag.StudyTime);
	final static DicomAttributeIndex PIXEL_SPACING = new FixedDicomAttributeIndex(Tag.PixelSpacing);
	final static DicomAttributeIndex SLICE_THICKNESS = new FixedDicomAttributeIndex(Tag.SliceThickness);
	final static DicomAttributeIndex SERIES_NUMBER = new FixedDicomAttributeIndex(Tag.SeriesNumber);
	final static DicomAttributeIndex PATIENT_ID = new FixedDicomAttributeIndex(Tag.PatientID);
	static {
		final Collection<DicomAttributeIndex> tags = Arrays.asList(
				STUDY_DATE, STUDY_TIME, PIXEL_SPACING, SLICE_THICKNESS, SERIES_NUMBER
		);
		try {
			fs = new EnumeratedMetadataStore(Collections.singleton(fsdir), tags);
		} catch (IOException e) {
			throw new RuntimeException(e);
		} catch (SQLException e) {
			throw new RuntimeException(e);
		}
	}

	@Test
	public final void testAttrAdapter() {
		AttrAdapter aa = new AttrAdapter(fs);
		assertNotNull(aa);
	}

	@Test
	public final void testAddSet() {
		AttrDefSet attrSet = new AttrDefSet();
		attrSet.add("foo:bar", new FixedDicomAttributeIndex(0));
		attrSet.add("bar:baz", new FixedDicomAttributeIndex(1));
		AttrAdapter aa = new AttrAdapter(fs);
		aa.add(attrSet);
		try {
			aa.add(new TestAttrDef.Text("foo:bar", 1));
			fail("Attempted attribute redefinition must result in assertion failure");
		} catch (Throwable e) {
			assertTrue(e instanceof IllegalArgumentException);
		}
	}

	@Test
	public final void testAddAttr() {
		AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Text("just date", Tag.StudyDate));
	}

	@Test
	public final void testRemoveString() {
		AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", Tag.StudyDate));
		assertEquals(1, aa.remove("just-date"));

		aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", STUDY_DATE));
		assertEquals(1, aa.remove("date-and-time"));

		aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", Tag.StudyDate));
		assertEquals(0, aa.remove("foo"));
		assertEquals(2, aa.remove("date-and-time", "just-date"));
		assertEquals(0, aa.remove("just-date"));

		aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", STUDY_DATE));
		assertEquals(1, aa.remove("date-and-time", "foo"));
	}

	@Test
	public final void testRemoveInt() {
		AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", STUDY_DATE));
		assertEquals(1, aa.remove(STUDY_TIME));
		assertEquals(1, aa.remove(STUDY_DATE));
		assertEquals(0, aa.remove(STUDY_TIME));

		aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", STUDY_DATE));
		assertEquals(2, aa.remove(STUDY_DATE));
		assertEquals(0, aa.remove(STUDY_TIME));

		aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", STUDY_DATE));
		assertEquals(0, aa.remove(PATIENT_ID));
		assertEquals(2, aa.remove(STUDY_TIME, STUDY_DATE));
		assertEquals(0, aa.remove(STUDY_DATE));

		aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE, STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Text("just-date", STUDY_DATE));
		assertEquals(1, aa.remove(PATIENT_ID, STUDY_TIME));
	}


	@Test
	public final void testGetValuesGiven() {
		final Map<ExtAttrDef<DicomAttributeIndex,String>,Exception> failures = Maps.newHashMap();
		final AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("voxelRes", PIXEL_SPACING, SLICE_THICKNESS) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String vrxy = attrs.get(PIXEL_SPACING).replaceAll("\\\\", ", ");
				return vrxy + ", " + attrs.get(SLICE_THICKNESS);
			}
		});
		aa.add(new TestAttrDef.Empty("empty"));
		Map<DicomAttributeIndex,String> scanSpec = Maps.newHashMap();
		scanSpec.put(SERIES_NUMBER, "4");
		List<ExtAttrValue> vals = null;
		try {
			vals = aa.getValuesGiven(scanSpec, failures);
			assertTrue(failures.isEmpty());
		} catch (ExtAttrException e) {
			fail(e.getMessage());
		}

		assertNotNull(vals);
		assert vals != null;
		assertEquals(2, vals.size());
		ExtAttrValue val = vals.get(0);
		assertEquals("voxelRes", val.getName());
		assertEquals("1, 1, 1", val.getText());
		assertEquals("empty", vals.get(1).getName());
	}

	@Test
	public final void testGetValues() {
		final Map<ExtAttrDef<DicomAttributeIndex,String>,Exception> failures = Maps.newHashMap();

		final AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Abstract("date-and-time", STUDY_DATE,STUDY_TIME) {
			@Override
			public String convertText(Map<DicomAttributeIndex,String> attrs) {
				String dt = attrs.get(STUDY_DATE) + " at " + attrs.get(STUDY_TIME);
				return dt;
			}
		});
		aa.add(new TestAttrDef.Empty("empty"));
		List<ExtAttrValue> vals = null;
		try {
			vals = aa.getValues(failures);
			assertTrue(failures.isEmpty());
		} catch (ExtAttrException e) {
			fail(e.getMessage());
		}

		assertNotNull(vals);
		assert vals != null;
		assertEquals(2, vals.size());
		ExtAttrValue val = vals.get(0);
		assertEquals("date-and-time", val.getName());
		assertEquals("20061214 at 091206.156000", val.getText());
		val = vals.get(1);
		assertEquals("empty", val.getName());
	}


	@Test
	public final void testGetMultipleValuesGiven() {
		final Map<ExtAttrDef<DicomAttributeIndex,String>,Exception> failures = Maps.newHashMap();
		final AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Text("series number", SERIES_NUMBER));
		aa.add(new TestAttrDef.Empty("empty"));	// this causes problems
		Map<DicomAttributeIndex,String> scanSpec = Maps.newHashMap();
		scanSpec.put(STUDY_DATE, "20061214");
		final List<Set<ExtAttrValue>> vals;
		try {
			vals = aa.getMultipleValuesGiven(scanSpec, failures);
		} catch (ConversionFailureException e) {
			fail(e.getMessage() + " for " + e.getAttr());
			return;
		} catch (ExtAttrException e) {
			fail(e.getMessage());
			return;
		}
		assertNotNull(vals);
		assert vals != null;

		assertEquals(2, vals.size());
		assertEquals(3, vals.get(0).size());
		assertEquals(1, vals.get(1).size());        // only one value (null) of empty attribute
	}

	@Test
	public final void testGetMultipleValues() {
		final Map<ExtAttrDef<DicomAttributeIndex,String>,Exception> failures = Maps.newHashMap();
		final AttrAdapter aa = new AttrAdapter(fs);
		aa.add(new TestAttrDef.Text("series number", SERIES_NUMBER));
		aa.add(new TestAttrDef.Empty("empty"));
		List<Set<ExtAttrValue>> vals = null;
		try {
			vals = aa.getMultipleValuesGiven(new HashMap<DicomAttributeIndex,String>(), failures);
		} catch (ExtAttrException e) {
			fail(e.getMessage());
		}
		assertNotNull(vals);
		assert vals != null;
		assertEquals(2, vals.size());
		assertEquals(3, vals.get(0).size());
		assertEquals(1, vals.get(1).size());
	}
}
