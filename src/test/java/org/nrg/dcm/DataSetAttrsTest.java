package org.nrg.dcm;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import org.apache.log4j.BasicConfigurator;
import org.dcm4che2.data.BasicDicomObject;
import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.data.VR;

import org.junit.Before;
import org.junit.Test;

import org.nrg.attr.ConversionFailureException;

public class DataSetAttrsTest {
  // These parameters are all dependent on one specific dataset I use for testing.
  final private File dir = new File(System.getProperty("test.data.dir"));
  final private File dataDir = new File(dir, "02061134");
  final private File headlessDir = new File(dir, "headless");
  final private File file = new File(dataDir, "03751911");
  final private File headless = new File(headlessDir, "03751309");

  final private String sequenceName = "*tfl3d1_ns";

  @Before
  public void setUp() throws Exception {
    BasicConfigurator.configure();
  }

  @Test
  public final void testDataSetAttrsFileInt() {
    try {
      final DataSetAttrs dsa = new DataSetAttrs(file, Tag.SequenceName);
      assertNotNull(dsa);
      final DataSetAttrs hdsa = new DataSetAttrs(headless, Tag.SequenceName);
      assertNotNull(hdsa);
    } catch (IOException e) {
      fail("DataSetAttrs() generated an IOException: " + e);
    }
  }

  @Test
  public final void testDataSetAttrsFileSetOfInteger() {
    Set<Integer> attrs = new HashSet<Integer>();

    // do it once with an empty attribute set...
    // empty attribute set is no longer allowed
//    try {
//      DataSetAttrs dsa = new DataSetAttrs(file, attrs);
//      assertNotNull(dsa);
//    } catch (IOException e) {
//      fail("DataSetAttrs() generated an IOException: " + e);
//    }

    attrs.add(Tag.SequenceName);
    attrs.add(Tag.AcquisitionDate);
    attrs.add(Tag.AcquisitionTime);
    attrs.add(Tag.OperatorName);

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
    Set<Integer> attrs = new HashSet<Integer>();
    DataSetAttrs dsa;

    attrs.add(Tag.SequenceName);

    // test some values without conversions,
    // and at least one value of each type requiring conversion
    try {
      dsa = new DataSetAttrs(file, attrs);
      assertNotNull(dsa);
      assertEquals(sequenceName, dsa.get(Tag.SequenceName));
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
      assertEquals("(0001,0001)", DataSetAttrs.convert(o, Tag.DataElementsSigned));
      assertEquals("(0002,0001)\\(0001,0003)", DataSetAttrs.convert(o, Tag.FailureAttributes));
    } catch (ConversionFailureException e) {
      fail(e.getMessage());
    }
  }
  
  @Test
  public void testProblemVRs() {
    try {
      final DataSetAttrs dsa = new DataSetAttrs(file, Tag.PixelData - 1);
      assertNotNull(dsa);
      assertEquals(sequenceName, dsa.get(Tag.SequenceName));
      assertEquals("IMAGE NUM 4", dsa.get(0x00291008));    // Siemens-specific, UN VR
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
      Iterator<Integer> tagi = dsa.iterator();
      assertNotNull(tagi);
      assertTrue(tagi.hasNext());
      assertEquals(Tag.SpecificCharacterSet, tagi.next());
      assertEquals(Tag.ImageType, tagi.next());
      assertEquals(Tag.SOPClassUID, tagi.next());
      // and on and on...
    } catch (IOException e) {
      fail(e.getMessage());
    }
  }
}
