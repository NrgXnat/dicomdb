/**
 * Copyright (c) 2006-2010 Washington University
 */
package org.nrg.dcm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.dcm4che2.data.Tag;
import org.junit.Test;
import org.nrg.attr.BasicExtAttrValue;
import org.nrg.attr.ExtAttrDef;
import org.nrg.attr.ExtAttrException;
import org.nrg.attr.ExtAttrValue;
import org.nrg.attr.MultiValueAttrDef;
import org.nrg.attr.NoUniqueValueException;
import org.nrg.util.FileURIOpener;

import com.google.common.base.Predicate;
import com.google.common.collect.Collections2;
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
            fs = EnumeratedMetadataStore.createHSQLDBBacked(tags, FileURIOpener.getInstance());
            fs.add(Collections.singleton(new URI(fsdir.getPath())));
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } catch (URISyntaxException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public final void testAttrAdapter() {
        AttrAdapter aa = new AttrAdapter(fs);
        assertNotNull(aa);
    }

    @Test
    public final void testAddAttr() {
        AttrAdapter aa = new AttrAdapter(fs);
        aa.add(new TestAttrDef.Text("just date", Tag.StudyDate));
    }


    @Test
    public final void testGetValuesGiven() throws ExtAttrException {
        final Map<ExtAttrDef<DicomAttributeIndex>,Throwable> failures = Maps.newHashMap();
        final AttrAdapter aa = new AttrAdapter(fs);
        aa.add(new TestAttrDef.Abstract<String>("voxelRes",
                PIXEL_SPACING, SLICE_THICKNESS) {
            public String start() { return null; }

            public String foldl(final String a, final Map<? extends DicomAttributeIndex,? extends String> m)
                    throws NoUniqueValueException {
                final String vrxy = m.get(PIXEL_SPACING).replaceAll("\\\\", ", ");
                final String v = vrxy + ", " + m.get(SLICE_THICKNESS);
                if (null == a || a.equals(v)) {
                    return v;
                } else {
                    throw new NoUniqueValueException(getName(), new String[]{a, v});
                }
            }

            public Iterable<ExtAttrValue> apply(final String value) {
                return Collections.<ExtAttrValue>singleton(new BasicExtAttrValue(getName(), value));
            }
        });
        aa.add(new TestAttrDef.Empty("empty"));
        Map<DicomAttributeIndex,String> scanSpec = Maps.newHashMap();
        scanSpec.put(SERIES_NUMBER, "4");
        List<ExtAttrValue> vals = aa.getValuesGiven(scanSpec, failures);
        assertTrue(failures.isEmpty());

        assertNotNull(vals);
        assert vals != null;
        assertEquals(2, vals.size());
        ExtAttrValue val = vals.get(0);
        assertEquals("voxelRes", val.getName());
        assertEquals("1, 1, 1", val.getText());
        assertEquals("empty", vals.get(1).getName());
    }

    @Test
    public final void testGetValues() throws ExtAttrException {
        final Map<ExtAttrDef<DicomAttributeIndex>,Throwable> failures = Maps.newHashMap();

        final AttrAdapter aa = new AttrAdapter(fs);
        aa.add(new TestAttrDef.Abstract<String>("date-and-time", STUDY_DATE,STUDY_TIME) {
            public String start() { return null; }

            public String foldl(final String a, final Map<? extends DicomAttributeIndex,? extends String> m)
                    throws NoUniqueValueException {
                final String v = m.get(STUDY_DATE) + " at " + m.get(STUDY_TIME);
                if (null == a || a.equals(v)) {
                    return v;
                } else {
                    throw new NoUniqueValueException(getName(), new String[]{a, v});
                }
            }

            public Iterable<ExtAttrValue> apply(final String value) {
                return Collections.<ExtAttrValue>singleton(new BasicExtAttrValue(getName(), value));
            }
        });
        aa.add(new TestAttrDef.Empty("empty"));
        List<ExtAttrValue> vals = aa.getValues(failures);
        assertTrue(failures.isEmpty());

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
    public final void testGetMultipleValues() throws ExtAttrException {
        final Map<ExtAttrDef<DicomAttributeIndex>,Throwable> failures = Maps.newHashMap();
        final AttrAdapter aa = new AttrAdapter(fs);
        aa.add(MultiValueAttrDef.wrap(new TestAttrDef.Text("series number", SERIES_NUMBER)));
        aa.add(new TestAttrDef.Empty("empty"));
        Map<DicomAttributeIndex,String> scanSpec = Maps.newHashMap();
        scanSpec.put(STUDY_DATE, "20061214");
        final List<ExtAttrValue> vals = aa.getValuesGiven(scanSpec, failures);
        assertNotNull(vals);
        assert vals != null;

        assertEquals(4, vals.size());
        assertEquals(3, Collections2.filter(vals, new Predicate<ExtAttrValue>() {
            public boolean apply(final ExtAttrValue v) {
                return "series number".equals(v.getName());
            }
        }).size());
    }

    /*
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
     */
}
