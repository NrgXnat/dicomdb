/**
 * Copyright (c) 2006-2011 Washington University
 */
package org.nrg.dcm;

import static org.junit.Assert.*;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import org.dcm4che2.data.BasicDicomObject;
import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.data.VR;
import org.dcm4che2.io.DicomInputStream;
import org.dcm4che2.io.DicomOutputStream;

import org.junit.Test;

import org.nrg.attr.ConversionFailureException;

import com.google.common.collect.Sets;

/**
 * 
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public class DataSetAttrsTest {
    // Tests based on the sample1 dataset, with each file gzipped
    private static final File dataDir = new File(System.getProperty("sample.data.dir"));
    private static final File file = new File(dataDir, "1.MR.head_DHead.4.1.20061214.091206.156000.1632817982.dcm.gz");
    private static final File headless;
    static {
        try {
            headless = File.createTempFile("headless", ".dcm");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static final DicomAttributeIndex SEQUENCE_NAME = new FixedDicomAttributeIndex(Tag.SequenceName);
    private static final DicomAttributeIndex ACQUISITION_DATE = new FixedDicomAttributeIndex(Tag.AcquisitionDate);
    private static final DicomAttributeIndex ACQUISITION_TIME = new FixedDicomAttributeIndex(Tag.AcquisitionTime);
    private static final DicomAttributeIndex OPERATORS_NAME = new FixedDicomAttributeIndex(Tag.OperatorsName);

    private static final DicomAttributeIndex SPECIFIC_CHARACTER_SET = new FixedDicomAttributeIndex(Tag.SpecificCharacterSet);
    private static final DicomAttributeIndex IMAGE_TYPE = new FixedDicomAttributeIndex(Tag.ImageType);
    private static final DicomAttributeIndex INSTANCE_CREATION_DATE = new FixedDicomAttributeIndex(Tag.InstanceCreationDate);
    private static final DicomAttributeIndex INSTANCE_CREATION_TIME = new FixedDicomAttributeIndex(Tag.InstanceCreationTime);
    private static final DicomAttributeIndex SOP_CLASS_UID = new FixedDicomAttributeIndex(Tag.SOPClassUID);

    private static final String sequenceName = "*tfl3d1_ns";

    private static final String GZIP_SUFFIX = ".gz";

    private static final DicomObject readPart10File(final File f) throws IOException {
        InputStream fin = new FileInputStream(file);
        try {
            if (file.getName().endsWith(GZIP_SUFFIX)) {
                fin = new GZIPInputStream(fin);
            }
            final BufferedInputStream bin = new BufferedInputStream(fin);
            try {
                final DicomInputStream in = new DicomInputStream(bin);
                try {
                    final DicomObject o = in.readDicomObject();
                    if (o.contains(Tag.FileMetaInformationVersion)) {
                        // looks part 10 compliant; assume it's valid
                        return o;
                    } else {
                        throw new IOException(file.getPath()
                                + " is not a valid DICOM file: no part 10 header");
                    }
                } catch (IOException e) {
                    throw e;
                } finally {
                    try { in.close(); } catch (IOException ignore) {}
                }
            } finally {
                try { bin.close(); } catch (IOException ignore) {}
            }
        } finally {
            try { fin.close(); } catch (IOException ignore) {}
        }
    }


    private static final void makeFMIlessCopy(final File dest, final File source)
    throws IOException {
        final DicomObject o = readPart10File(source);
        final DicomOutputStream dos = new DicomOutputStream(dest);
        try {
            dos.writeDataset(o, o.getString(Tag.TransferSyntaxUID));
        } finally {
            dos.close();
        }
    }


    @Test
    public final void testDataSetAttrsFileInt() {
        try {
            final DataSetAttrs dsa = new DataSetAttrs(file);
            assertNotNull(dsa);

            makeFMIlessCopy(headless, file);
            final DataSetAttrs hdsa = new DataSetAttrs(headless);
            assertNotNull(hdsa);
        } catch (IOException e) {
            fail("DataSetAttrs() generated an IOException: " + e);
        } finally {
            headless.delete();
        }
    }

    @Test
    public final void testDataSetAttrsFileSetOfInteger() {
        Set<DicomAttributeIndex> attrs = Sets.newHashSet();

        // do it once with an empty attribute set...
        // empty attribute set is no longer allowed
        //    try {
        //      DataSetAttrs dsa = new DataSetAttrs(file, attrs);
        //      assertNotNull(dsa);
        //    } catch (IOException e) {
        //      fail("DataSetAttrs() generated an IOException: " + e);
        //    }

        attrs.add(SEQUENCE_NAME);
        attrs.add(ACQUISITION_DATE);
        attrs.add(ACQUISITION_TIME);
        attrs.add(OPERATORS_NAME);

        // and again with a nonempty set
        try {
            DataSetAttrs dsa = new DataSetAttrs(file, attrs);
            assertNotNull(dsa);
        } catch (IOException e) {
            fail("DataSetAttrs() generated an IOException: " + e);
        }
    }

    @Test
    public final void testDataSetAttrsFile() {
        try {
            DataSetAttrs dsa = new DataSetAttrs(file);
            assertNotNull(dsa);
        } catch (IOException e) {
            fail("DataSetAttrs() generated an IOException: " + e);
        }
    }

    @Test
    public final void testGet() {
        Set<DicomAttributeIndex> attrs = Sets.newHashSet();
        DataSetAttrs dsa;

        attrs.add(SEQUENCE_NAME);

        // test some values without conversions,
        // and at least one value of each type requiring conversion
        try {
            dsa = new DataSetAttrs(file, attrs);
            assertNotNull(dsa);
            assertEquals(sequenceName, dsa.get(SEQUENCE_NAME));
        } catch (IOException e) {
            fail("DataSetAttrs() generated an IOException: " + e);
        } catch (ConversionFailureException e) {
            fail("DataSetAttrs() generated a conversion failure exception: " + e);
        }
    }

    @Test
    public void testConvert() {
        try {
            final DicomObject o = new BasicDicomObject();
            o.putInt(Tag.DataElementsSigned, VR.AT, 0x00010001);
            o.putInts(Tag.FailureAttributes, VR.AT, new int[]{0x00020001,0x00010003});
            assertEquals("(0001,0001)", DataSetAttrs.convert(o, new FixedDicomAttributeIndex(Tag.DataElementsSigned)));
            assertEquals("(0002,0001)\\(0001,0003)", DataSetAttrs.convert(o, new FixedDicomAttributeIndex(Tag.FailureAttributes)));
        } catch (ConversionFailureException e) {
            fail(e.getMessage());
        }
    }

    @Test
    public void testProblemVRs() {
        try {
            final DataSetAttrs dsa = new DataSetAttrs(file, Tag.PixelData - 1);
            assertNotNull(dsa);
            assertEquals(sequenceName, dsa.get(SEQUENCE_NAME));
            assertEquals("IMAGE NUM 4", dsa.get(new FixedDicomAttributeIndex(0x00291008)));    // Siemens-specific, UN VR
            //      assertEquals("(sequence)", dsa.get(Tag.IconImageSequence)); // SQ
            // Problem VR AT is tested in testConvert()
        } catch (IOException e) {
            fail(e.getMessage());
        } catch (ConversionFailureException e) {
            fail(e.getMessage());
        }
    }

    @Test
    public void testIterator() {
        try {
            DataSetAttrs dsa = new DataSetAttrs(file, Tag.PixelData - 1);
            assertNotNull(dsa);
            final Iterator<DicomAttributeIndex> tagi = dsa.iterator();
            assertNotNull(tagi);
            assertTrue(tagi.hasNext());
            assertEquals(SPECIFIC_CHARACTER_SET, tagi.next());
            assertEquals(IMAGE_TYPE, tagi.next());
            assertEquals(INSTANCE_CREATION_DATE, tagi.next());
            assertEquals(INSTANCE_CREATION_TIME, tagi.next());
            assertEquals(SOP_CLASS_UID, tagi.next());
            // and on and on...
        } catch (IOException e) {
            fail(e.getMessage());
        }
    }
}
