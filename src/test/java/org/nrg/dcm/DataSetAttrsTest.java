/**
 * Copyright (c) 2006-2011 Washington University
 */
package org.nrg.dcm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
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
}
