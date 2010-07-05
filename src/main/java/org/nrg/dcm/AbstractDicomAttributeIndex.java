/**
 * Copyright (c) 2010 Washington University
 */
package org.nrg.dcm;

import org.dcm4che2.data.DicomElement;
import org.dcm4che2.data.DicomObject;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
abstract class AbstractDicomAttributeIndex implements DicomAttributeIndex {
	private static final int compare(final int[] a0, final int[] a1) {
		for (int i = 0; i < a0.length && i < a1.length; i++) {
			if (a0[i] != a1[i]) {
				return a0[i] - a1[i];
			}
		}
		return a0.length - a1.length;
	}  

	/* (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#compareTo(org.nrg.dcm.DicomAttributeIndex, org.dcm4che2.data.DicomObject)
	 */
	public final int compareTo(final DicomAttributeIndex other, final DicomObject context) {
		return compare(getPath(context), other.getPath(context));
	}

	/*
	 * (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#getAttributeName(org.dcm4che2.data.DicomObject)
	 */
	public final String getAttributeName(DicomObject o) {
		final int[] path = getPath(o);
		return 0 == path.length ? null : o.nameOf(path[path.length - 1]);
	}

	/*
	 * (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#getElement(org.dcm4che2.data.DicomObject)
	 */
	public DicomElement getElement(final DicomObject o) {
		return o.get(getPath(o));
	}

	/* (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#getString(org.dcm4che2.data.DicomObject)
	 */
	public final String getString(final DicomObject o) {
		return o.getString(getPath(o));
	}

	/* (non-Javadoc)
	 * @see org.nrg.dcm.DicomAttributeIndex#getStrings(org.dcm4che2.data.DicomObject)
	 */
	public final String[] getStrings(final DicomObject o) {
		return o.getStrings(getPath(o));
	}
}
