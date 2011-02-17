/**
 * Copyright (c) 2006-2010 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;

import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.DicomElement;
import org.dcm4che2.data.Tag;
import org.dcm4che2.data.VR;
import org.dcm4che2.util.TagUtils;

import org.nrg.attr.ConversionFailureException;

import com.google.common.base.Function;
import com.google.common.base.Joiner;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Sets;

/**
 * Manages reading DICOM files and retrieving attribute values.
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public final class DataSetAttrs implements Iterable<DicomAttributeIndex> {
	private static final Comparator<DicomAttributeIndex> comparator = new DicomAttributeIndex.Comparator();
	private final DicomObject o;
	private final SortedSet<DicomAttributeIndex> tagSet;

	DataSetAttrs(final DicomObject o, final int maxTag) {
		this.o = o;
		this.tagSet = Sets.newTreeSet(comparator);
		for (final Iterator<DicomElement> ei = o.datasetIterator(); ei.hasNext(); ) {
			final DicomElement e = ei.next();
			if (e.tag() > maxTag) {
				break;
			}
			if (!ignoredVRs.contains(e.vr())) {
				tagSet.add(new FixedDicomAttributeIndex(e.tag()));
			}
		}
	}

	DataSetAttrs(final DicomObject o, final Collection<DicomAttributeIndex> indices) {
		this.o = o;
		this.tagSet = Sets.newTreeSet(comparator);
		tagSet.addAll(indices);
	}

	/**
	 * @param file DICOM file from which attributes are to be read
	 * @param maxTag largest tag value of attributes to be read
	 * @throws IOException if file is empty or not a DICOM file
	 */
	DataSetAttrs(final File file, final int maxTag) throws IOException {
		this(DicomUtils.read(file, maxTag), maxTag);
	}

	DataSetAttrs(final File file, final Collection<DicomAttributeIndex> tags) throws IOException {
		this(DicomUtils.read(file, Tag.PixelData - 1), tags);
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
		sb.append(Iterables.transform(tagSet,
				new Function<DicomAttributeIndex,String>() {
			public String apply(final DicomAttributeIndex i) {
				return i.getAttributeName(o);
			}
		}));
		return sb.toString();
	}


	private interface Converter {
		public String convert(DicomObject o, DicomElement e) throws ConversionFailureException;
	}

	private final static Map<VR,Converter> conversions = ImmutableMap.of(
			VR.SQ, new Converter() {
				static final String sequenceDisplay = "(sequence)";
				public String convert(final DicomObject o, final DicomElement e) throws ConversionFailureException {
					throw new ConversionFailureException(e.tag(), sequenceDisplay,
					"no conversion defined for data type SQ");
				}
			},

			VR.UN, new Converter() {
				public String convert(final DicomObject o, final DicomElement e) {
					return e.getString(o.getSpecificCharacterSet(), false);
				}
			},

			VR.AT, new Converter() {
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
			},

			VR.OB, new Converter() {
				public String convert(final DicomObject o, final DicomElement e) {
					return VR.OB.toString(e.getBytes(), o.bigEndian(), o.getSpecificCharacterSet());
				}
			});

	private final static Set<VR> ignoredVRs = ImmutableSet.of(VR.SQ);


	/**
	 * Extracts a string representation of the given tag from the given DICOM object
	 * @param o DICOM object
	 * @param tag attribute tag
	 * @return string representation of the value, or null if not present in the given object
	 * @throws ConversionFailureException if no string representation is available for the attribute's VR
	 */
	public static String convert(final DicomObject o, final DicomAttributeIndex tag)
	throws ConversionFailureException {
		final DicomElement de = tag.getElement(o);
		if (null == de) return null;
		final VR vr = de.vr();
		if (conversions.containsKey(vr)) {
			return conversions.get(vr).convert(o, de);
		} else {
			// all other data types can be treated as simple strings, maybe with
			// multiple values separated by backslashes.  Join these.
			try {
				return Joiner.on('\\').join(de.getStrings(o.getSpecificCharacterSet(), false));
			} catch (UnsupportedOperationException e) {
				throw new ConversionFailureException(tag, de.getBytes(),
						"conversion failed for " + TagUtils.toString(de.tag()) + " VR " + vr, e);
			} catch (IllegalArgumentException e) {
			    throw new ConversionFailureException(tag, de.getBytes(),
			            "conversion failed for " + TagUtils.toString(de.tag()) + " VR " + vr, e);
			}
		}
	}

	/*
	public String getString(final DicomAttributeIndex tag) {
		return tag.getString(o);
	}

	public String getString(final DicomAttributeIndex tag, final String defaultValue) {
		return tag.getString(o, defaultValue);
	}
	*/

	/**
	 * Retrieves the value of the indicated attribute from this data set. Performs
	 * conversions for a few selected types: VR TM -> xs:time, VR DA -> xs:date
	 * @param tag attribute for which value is requested
	 * @return attribute value
	 * @throws ConversionFailureException
	 */
	public String get(final DicomAttributeIndex index) throws ConversionFailureException {	
		return convert(o, index);
	}

	/*
	 * (non-Javadoc)
	 * @see java.lang.Iterable#iterator()
	 */
	public Iterator<DicomAttributeIndex> iterator() {
		return Iterables.unmodifiableIterable(tagSet).iterator();
	}
}