/**
 * $Id: DataSetAttrs.java,v 1.9 2008/01/10 15:19:44 karchie Exp $
 * Copyright (c) 2006,2007 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.util.Collection;
import java.util.Iterator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.HashSet;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;

import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.DicomElement;
import org.dcm4che2.data.Tag;
import org.dcm4che2.data.VR;
import org.dcm4che2.io.DicomInputStream;
import org.dcm4che2.io.StopTagInputHandler;
import org.dcm4che2.util.StringUtils;
import org.dcm4che2.util.TagUtils;

import org.nrg.attr.ConversionFailureException;

/**
 * Manages reading DICOM files and retrieving attribute values.
 * @author Kevin A. Archie <karchie@npg.wustl.edu>
 * @version $Revision: 1.9 $
 *
 */
public final class DataSetAttrs implements Iterable<Integer> {
  private final DicomObject o;
  private final int maxTag;
  private final SortedSet<Integer> tagSet;

  private final static String GZIP_SUFFIX = ".gz";

  /**
   * @param file DICOM file from which attributes are to be read
   * @param maxTag largest tag value of attributes to be read
   * @throws IOException if file is empty or not a DICOM file
   */
  DataSetAttrs(final File file, final int maxTag) throws IOException {
    this.maxTag = maxTag;
    o = read(file, maxTag);
    tagSet = new TreeSet<Integer>();
    for (final Iterator<DicomElement> ei = o.datasetIterator(); ei.hasNext(); ) {
      final DicomElement e = ei.next();
      if (!ignoredVRs.contains(e.vr()))
        tagSet.add(e.tag());
    }

  }

  DataSetAttrs(final File file, final Collection<Integer> tags) throws IOException {
    if (tags.isEmpty())
      throw new IllegalArgumentException("DataSetAttrs taglist must not be empty");
    tagSet = new TreeSet<Integer>(tags);
    maxTag = tagSet.last();
    o = read(file, maxTag);
  }

  DataSetAttrs(final File file) throws IOException {
    this(file,Integer.MAX_VALUE);
  }


  public String toString() {
    final StringBuilder sb = new StringBuilder(super.toString());
    sb.append(new Utils.Mapper<Integer,String>(tagSet) {
      protected String of(Integer i) { return TagUtils.toString(i); }
    }.map());
    return sb.toString();
  }

  private static DicomObject read(final File file, final int maxTag)
  throws IOException {
    InputStream fin = new FileInputStream(file);
    try {
      if (file.getName().endsWith(GZIP_SUFFIX)) {
        fin = new GZIPInputStream(fin);
      }
      final BufferedInputStream bin = new BufferedInputStream(fin);
      try {
        final DicomInputStream in = new DicomInputStream(bin);
        try {
          if (maxTag > 0) {
            in.setHandler(new StopTagInputHandler(maxTag));
          }
          final DicomObject o = in.readDicomObject();
          if (o.contains(Tag.FileMetaInformationVersion)) {
            // looks part 10 compliant; assume it's valid
            return o;
          } else if (maxTag > 0 && maxTag < Tag.SOPClassUID) {
            // A non-part-10 compliant file might still be usable; a
            // good test is to see whether the SOP Class UID is set
            // (it's required).  If we haven't read that attribute
            // because the stop tag is too low, try again with a
            // larger stop tag.
            return read(file, Tag.SOPClassUID);
          } else if (o.contains(Tag.SOPClassUID)) {
            // non-part-10 compliant file has SOP Class UID set; it's
            // probably okay.
            return o;
          } else {
            throw new IOException(file.getPath()
                + " is not a valid DICOM object:"
                + " no SOP class UID");
          }
        } catch (IOException e) {
          throw e;
        } catch (Exception e) {
          throw new IOException(file.getPath() + " could not be read: "
              + e.getMessage());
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


  private interface Converter {
    public String convert(DicomObject o, DicomElement e) throws ConversionFailureException;
  }

  private final static Map<VR,Converter> conversions = new HashMap<VR,Converter>();
  static {
    conversions.put(VR.SQ, new Converter() {
      static final String sequenceDisplay = "(sequence)";
      public String convert(final DicomObject o, final DicomElement e) throws ConversionFailureException {
        throw new ConversionFailureException(e.tag(), sequenceDisplay,
        "no conversion defined for data type SQ");
      }
    });

    conversions.put(VR.UN, new Converter() {
      public String convert(final DicomObject o, final DicomElement e) {
        return e.getString(o.getSpecificCharacterSet(), false);
      }
    });

    conversions.put(VR.AT, new Converter() {
      public String convert(final DicomObject o, final DicomElement e) {
        final int[] vals = e.getInts(false);
        final StringBuilder sb = new StringBuilder();
        if (vals.length > 0)
          sb.append(TagUtils.toString(vals[0]));
        for (int i = 1; i < vals.length; i++) {
          sb.append('\\');
          sb.append(TagUtils.toString(vals[i]));
        }
        return sb.toString();
      }
    });

    conversions.put(VR.OB, new Converter() {
      public String convert(final DicomObject o, final DicomElement e) {
        return VR.OB.toString(e.getBytes(), o.bigEndian(), o.getSpecificCharacterSet());
      }
    });
  }

  private final static Set<VR> ignoredVRs = new HashSet<VR>();
  static {
    ignoredVRs.add(VR.SQ);
  }


  public static String convert(final DicomObject o, final int tag) throws ConversionFailureException {
    final DicomElement de = o.get(tag);
    if (null == de) return null;
    final VR vr = de.vr();
    if (conversions.containsKey(vr)) {
      return conversions.get(vr).convert(o, de);
    } else {
      // all other data types can be treated as simple strings, maybe with
      // multiple values separated by backslashes.  Join these.
      try {
        return StringUtils.join(de.getStrings(o.getSpecificCharacterSet(), false), '\\');
      } catch (UnsupportedOperationException e) {
        throw new ConversionFailureException(tag, o.getBytes(tag), "conversion failed for " +
            TagUtils.toString(tag) + " VR " + vr, e);
      }
    }
  }

  /**
   * Retrieves the value of the indicated attribute from this data set. Performs
   * conversions for a few selected types: VR TM -> xs:time, VR DA -> xs:date
   * @param tag attribute for which value is requested
   * @return attribute value
   * @throws ConversionFailureException
   */
  String get(final int tag) throws ConversionFailureException {	
    if (tag > maxTag)
      throw new IndexOutOfBoundsException("Cannot retrieve tag " + TagUtils.toString(tag)
          + " from object with maximum tag " + TagUtils.toString(maxTag));
    return convert(o, tag);
  }

  public Iterator<Integer> iterator() {
    return tagSet.iterator();
  }
}