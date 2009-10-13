/**
 * Copyright (c) 2006-2009 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.util.Collection;
import java.util.Collections;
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
 *
 */
public final class DataSetAttrs implements Iterable<Integer> {
  private final static String GZIP_SUFFIX = ".gz";

  private final DicomObject o;
  private final int maxTag;
  private final SortedSet<Integer> tagSet;

  DataSetAttrs(final DicomObject o, final int maxTag) {
    this.maxTag = maxTag;
    this.o = o;
    this.tagSet = new TreeSet<Integer>();
    for (final Iterator<DicomElement> ei = o.datasetIterator(); ei.hasNext(); ) {
      final DicomElement e = ei.next();
      if (!ignoredVRs.contains(e.vr())) {
        tagSet.add(e.tag());
      }
    }
  }
  
  DataSetAttrs(final DicomObject o, final Collection<Integer> tags) {
    this.o = o;
    this.tagSet = new TreeSet<Integer>(tags);
    this.maxTag = tagSet.last();
  }
  
  /**
   * @param file DICOM file from which attributes are to be read
   * @param maxTag largest tag value of attributes to be read
   * @throws IOException if file is empty or not a DICOM file
   */
  DataSetAttrs(final File file, final int maxTag) throws IOException {
    this(read(file, maxTag), maxTag);
  }
  
  DataSetAttrs(final File file, final Collection<Integer> tags) throws IOException {
    this(read(file, Collections.max(tags)), tags);
  }
  
  DataSetAttrs(final File file) throws IOException {
    this(file,Integer.MAX_VALUE);
  }

  /*
   * (non-Javadoc)
   * @see java.lang.Object#toString()
   */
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
            // Always load the SOP Class UID, at least.
            in.setHandler(new StopTagInputHandler(1 + Math.max(maxTag, Tag.SOPClassUID)));
          }
          final DicomObject o = in.readDicomObject();
          if (o.contains(Tag.FileMetaInformationVersion)) {
            // looks part 10 compliant; assume it's valid
            return o;
          } else if (o.contains(Tag.SOPClassUID)) {
            // non-part-10 compliant file has SOP Class UID set; it's
            // probably okay.
            return o;
          } else {
            throw new IOException(file.getPath()
                + " is not a valid DICOM object: no SOP class UID");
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
        if (vals.length > 0) {
          sb.append(TagUtils.toString(vals[0]));
        }
        for (int i = 1; i < vals.length; i++) {
          sb.append('\\').append(TagUtils.toString(vals[i]));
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


  /**
   * Extracts a string representation of the given tag from the given DICOM object
   * @param o DICOM object
   * @param tag attribute tag
   * @return string representation of the value, or null if not present in the given object
   * @throws ConversionFailureException if no string representation is available for the attribute's VR
   */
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


  public String getString(final int tag) {
    return o.getString(tag);
  }
  
  public String getString(final int tag, final String defaultValue) {
    return o.contains(tag) ? o.getString(tag) : defaultValue;
  }
  
  /**
   * Retrieves the value of the indicated attribute from this data set. Performs
   * conversions for a few selected types: VR TM -> xs:time, VR DA -> xs:date
   * @param tag attribute for which value is requested
   * @return attribute value
   * @throws ConversionFailureException
   */
  public String get(final int tag) throws ConversionFailureException {	
    if (tag > maxTag) {
      throw new IndexOutOfBoundsException("Cannot retrieve tag " + TagUtils.toString(tag)
          + " from object with maximum tag " + TagUtils.toString(maxTag));
    }
    return convert(o, tag);
  }

  /*
   * (non-Javadoc)
   * @see java.lang.Iterable#iterator()
   */
  public Iterator<Integer> iterator() {
    return Collections.unmodifiableCollection(tagSet).iterator();
  }
}