/**
 * 
 */
package org.nrg.dcm;

/**
 * @author Kevin A. Archie <karchie@npg.wustl.edu>
 * @version $Revision: 1.1 $
 */
public abstract class DicomException extends Exception {
	public DicomException(String arg0) {
		super(arg0);
	}

	public DicomException(Throwable arg0) {
		super(arg0);
	}

	public DicomException(String arg0, Throwable arg1) {
		super(arg0, arg1);
	}

}
