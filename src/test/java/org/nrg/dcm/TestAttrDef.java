/**
 * Copyright (c) 2006,2010 Washington University
 */
package org.nrg.dcm;


import java.util.Map;


import org.nrg.attr.ConversionFailureException;
import org.nrg.attr.ExtAttrDef;

/**
 * Specifies an external attribute in terms of underlying DICOM attributes.
 * Includes two ready-to-use subclasses for simple cases:
 * 
 * Text defines an element that has only a single text value,
 *      equal to the value of a single DICOM attribute
 * AttributesOnly defines an element that has only attributes (no text),
 *      each equal to the value of a single DICOM attribute
 * @author Kevin A. Archie <karchie@wustl.edu>
 */
public abstract class TestAttrDef implements ExtAttrDef<DicomAttributeIndex,String> {
	public abstract static class Abstract extends ExtAttrDef.Abstract<DicomAttributeIndex,String> {
		public Abstract(final String name, final DicomAttributeIndex...attrs) {
			super(name, attrs);
		}
	}

	public static class Constant extends ExtAttrDef.Constant<DicomAttributeIndex,String> {
		public Constant(final String name, final String value) {
			super(name,value);
		}
	}

	public static class Empty extends ExtAttrDef.Empty<DicomAttributeIndex,String> {
		public Empty(final String name) { super(name); }
	}

	public static class Text extends ExtAttrDef.Text<DicomAttributeIndex,String> {
		public Text(final String name, final DicomAttributeIndex attr, final String format) {
			super(name, attr, format);
		}

		public Text(final String name, final DicomAttributeIndex attr) { super(name, attr); }

		public Text(final String name, final int tag) {
			this(name, new FixedDicomAttributeIndex(tag));
		}
	}

	/**
	 * Defines a translation from one DICOM attribute to one external numeric
	 * value; throws an exception if the value is not a valid number
	 */
	public static class Real extends ExtAttrDef.Abstract<DicomAttributeIndex,String> {
		@Override
		public String convertText(final Map<DicomAttributeIndex,String> attrs) throws ConversionFailureException {
			assert getAttrs().size() == 1 : "Real attribute must have exactly one tag";
			final DicomAttributeIndex attr = getAttrs().get(0);
			if (attrs.get(attr) == null) {
				throw new ConversionFailureException(attr, "null", getName(), "undefined");
			}
			final float val;
			try {
				val = Float.parseFloat(attrs.get(attr));
			} catch (NumberFormatException e) {
				throw new ConversionFailureException(attr, attrs.get(attr), getName(),
				"not valid real number");
			}
			return Float.toString(val);
		}
		public Real(String name, DicomAttributeIndex attr) { super(name, attr); }   
	}


	/**
	 * Defines a translation from one DICOM attribute to one external integer value.
	 * Constructor throws ConversionFailureException if the value cannot be converted to an integer
	 */
	public static class Int extends ExtAttrDef.Abstract<DicomAttributeIndex,String> {
		@Override
		public String convertText(final Map<DicomAttributeIndex,String> attrs) throws ConversionFailureException {
			assert getAttrs().size() == 1 : "Integer attribute must have exactly one tag";
			final DicomAttributeIndex attr = getAttrs().get(0);
			if (attrs.get(attr) == null)
				throw new ConversionFailureException(attr, "null", getName(), "undefined");
			final int val;
			try {
				val = Integer.parseInt(attrs.get(attr));
			} catch (NumberFormatException e) {
				throw new ConversionFailureException(attr, attrs.get(attr), getName(), "not valid integer");
			}
			return Integer.toString(val);
		}
		public Int(String name, DicomAttributeIndex attr) { super(name, attr); }
	}


	/**
	 * Defines a translation from DICOM to XML date format
	 * Constructor throws ConversionFailureException if value cannot be converted
	 */
	public static class Date extends ExtAttrDef.Abstract<DicomAttributeIndex,String> {
		@SuppressWarnings("fallthrough")
		@Override
		public String convertText(final Map<DicomAttributeIndex,String> attrs) throws ConversionFailureException {
			final String format = "%1$4s-%2$2s-%3$2s";
			assert getAttrs().size() == 1 : "Date attribute must have exactly one tag";
			final DicomAttributeIndex attr = getAttrs().get(0);
			final String dcm = attrs.get(attr);
			if (dcm == null) {
				throw new ConversionFailureException(attr, "null", getName(), "undefined");
			}
			switch (dcm.length()) {
			case 8: // DICOM v. 3.0 and later
				return String.format(format, dcm.substring(0,4), dcm.substring(4,6), dcm.substring(6,8));

			case 10:  // old DICOM
				if (dcm.charAt(4) == '.' && dcm.charAt(7) == '.')
					return String.format(format, dcm.substring(0,4), dcm.substring(5,7), dcm.substring(8,10));
				// else fall through to throw exception

			default:
				throw new ConversionFailureException(attr, dcm, getName(), "invalid");
			}
		}
		public Date(String name, DicomAttributeIndex attr) { super(name, attr); }
	}

	/**
	 * Defines a translation from DICOM to XML time format
	 * Constructor throws ConversionFailureException if value cannot be converted
	 */
	public static class Time extends ExtAttrDef.Abstract<DicomAttributeIndex,String> {
		//   @SuppressWarnings("fallthrough")
		@Override
		public String convertText(final Map<DicomAttributeIndex,String> attrs) throws ConversionFailureException {
			final String format = "%1$2s:%2$2s:%3$2s";
			assert getAttrs().size() == 1 : "Time attribute must have exactly one tag";
			final DicomAttributeIndex attr = getAttrs().get(0);
			final String dcm = attrs.get(attr);
			if (dcm == null)
				throw new ConversionFailureException(attr, "null", getName(), "undefined");
			if (dcm.indexOf(':') > 0) {
				// looks like old DICOM format
				if (dcm.length() >= 8 && dcm.charAt(2) == ':' && dcm.charAt(4) == ':')
					return dcm.substring(0,9);    // essentially same as XML format
			} else if (dcm.length() >= 6) {
				return String.format(format, dcm.substring(0,2), dcm.substring(2,4), dcm.substring(4,6));
			}
			throw new ConversionFailureException(attr, dcm, getName(), "invalid");
		}
		public Time(String name, DicomAttributeIndex attr) { super(name, attr); }
	}

	/**
	 * Defines an external attribute for which the value element will
	 * have no text, only attributes.
	 */
	public static class AttributesOnly extends ExtAttrDef.AttributesOnly<DicomAttributeIndex,String> {
		public AttributesOnly(String name, String[] attrs, DicomAttributeIndex[] nativeAttrs) {
			super(name,attrs,nativeAttrs);
		}

		public AttributesOnly(String name, String attr, DicomAttributeIndex nativeAttr) {
			this(name, new String[]{attr}, new DicomAttributeIndex[]{nativeAttr});
		}
	}

	public static class ValueWithAttributes extends ExtAttrDef.TextWithAttributes<DicomAttributeIndex,String> {
		public ValueWithAttributes(String name, DicomAttributeIndex valuev, final String[] attrs, final DicomAttributeIndex[] nattrs) {
			super(name, valuev, attrs, nattrs);
		}

		public ValueWithAttributes(String name, DicomAttributeIndex valuev, String attr, DicomAttributeIndex tag) {
			this(name, valuev, new String[]{attr}, new DicomAttributeIndex[]{tag});
		}
	}
}
