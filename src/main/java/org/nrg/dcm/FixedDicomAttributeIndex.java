/**
 * Copyright (c) 2010 Washington University
 */
package org.nrg.dcm;

import java.util.Arrays;

import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.util.TagUtils;


/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public final class FixedDicomAttributeIndex extends AbstractDicomAttributeIndex
		implements DicomAttributeIndex {
	public static final DicomAttributeIndex SOPClassUID = new FixedDicomAttributeIndex("SOPClassUID", Tag.SOPClassUID);
	public static final DicomAttributeIndex TransferSyntaxUID = new FixedDicomAttributeIndex("TransferSyntaxUID", Tag.TransferSyntaxUID);
	public static final DicomAttributeIndex StudyInstanceUID = new FixedDicomAttributeIndex("StudyInstanceUID", Tag.StudyInstanceUID);
	public static final DicomAttributeIndex SeriesInstanceUID = new FixedDicomAttributeIndex("SeriesInstanceUID", Tag.SeriesInstanceUID);
		
	private final int[] path;
	private final String column;
	
	public FixedDicomAttributeIndex(final String columnName, final int...tags) {
		if (0 == tags.length) {
			throw new IllegalArgumentException("must provide at least one tag");
		}
		path = new int[tags.length];
		System.arraycopy(tags, 0, path, 0, tags.length);

		column = columnName;
	}
	
	public FixedDicomAttributeIndex(final int...tags) {
		this(makeColumnName(tags), tags);
	}

	private static String makeColumnName(final int[] tags) {
		final StringBuilder sb = new StringBuilder("ft");
		sb.append(String.format("%1$08x", tags[0]));
		for (int i = 1; i < tags.length; i++) {
			sb.append("_").append(String.format("%1$08x", tags[i]));
		}
		return sb.toString();
	}
	
	/* (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#getColumnName()
	 */
	public String getColumnName() { return column; }

	/* (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#getPath(org.dcm4che2.data.DicomObject)
	 */
	public int[] getPath(final DicomObject _) { return path; }

	/*
	 * (non-Javadoc)
	 * @see java.lang.Object#toString()
	 */
	@Override
	public String toString() {
		final StringBuilder sb = new StringBuilder(super.toString());
		sb.append(TagUtils.toString(path[0]));
		for (int i = 1; i < path.length; i++) {
			sb.append("/").append(TagUtils.toString(path[i]));
		}
		return sb.toString();
	}
	
	/*
	 * (non-Javadoc)
	 * @see java.lang.Object#hashCode()
	 */
	@Override
	public int hashCode() {
		return Arrays.hashCode(path);
	}
	
	/*
	 * (non-Javadoc)
	 * @see java.lang.Object#equals(java.lang.Object)
	 */
	@Override
	public boolean equals(final Object o) {
		return o instanceof FixedDicomAttributeIndex &&
		Arrays.equals(path, ((FixedDicomAttributeIndex)o).path);
	}
	
	
	public static DicomAttributeIndex[] makeIndices(int...tags) {
		final DicomAttributeIndex[] indices = new DicomAttributeIndex[tags.length];
		for (int i = 0; i < tags.length; i++) {
			indices[i] = new FixedDicomAttributeIndex(tags[i]);
		}
		return indices;
	}
	
	public static DicomAttributeIndex[] makeIndices(Integer...tags) {
		final DicomAttributeIndex[] indices = new DicomAttributeIndex[tags.length];
		for (int i = 0; i < tags.length; i++) {
			indices[i] = new FixedDicomAttributeIndex(tags[i]);
		}
		return indices;
	}
}
