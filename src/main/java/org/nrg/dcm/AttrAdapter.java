/*
 * Copyright (c) 2006,2008-2010 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.lang.String;

import org.nrg.attr.AbstractAttrAdapter;
import org.nrg.attr.ExtAttrDef;
import org.nrg.attr.ExtAttrException;
import org.nrg.attr.ExtAttrValue;
import org.nrg.attr.NoUniqueValueException;
import org.nrg.attr.ReadableAttrDefSet;
import org.nrg.attr.ConversionFailureException;
import org.nrg.attr.ExtAttrDef.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * For a given FileSet, generates external attributes from the corresponding
 * DICOM fields.
 * 
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public class AttrAdapter extends AbstractAttrAdapter<DicomAttributeIndex,String> {
	private static final Map<DicomAttributeIndex,String> EMPTY_CONTEXT = Collections.emptyMap();

	private final Logger logger = LoggerFactory.getLogger(AttrAdapter.class);
	private final DicomMetadataStore store;
	private final Map<DicomAttributeIndex,String> context;

	public AttrAdapter(final DicomMetadataStore store, final Map<DicomAttributeIndex,String> context,
			final ReadableAttrDefSet<DicomAttributeIndex,String>...attrs) {
		super(new AttrDefSet(), attrs);
		this.store = store;
		this.context = Collections.unmodifiableMap(new LinkedHashMap<DicomAttributeIndex,String>(context));
	}

	/**
	 * Creates a new attribute adapter for the given FileSet
	 * @param store DICOM FileSet
	 * @param attrs AttributeSets for conversion
	 */
	public AttrAdapter(final DicomMetadataStore fs, final ReadableAttrDefSet<DicomAttributeIndex,String>...attrs) {
		this(fs, EMPTY_CONTEXT, attrs);
	}

	public Collection<Map<DicomAttributeIndex,String>>
	getUniqueCombinationsGivenValues(final Map<DicomAttributeIndex,String> given,
			final Collection<DicomAttributeIndex> attrs,
			final Map<DicomAttributeIndex,ConversionFailureException> failures)
			throws ExtAttrException {
		try {
			final Map<DicomAttributeIndex,String> g = new LinkedHashMap<DicomAttributeIndex,String>(context);
			g.putAll(given);
			return store.getUniqueCombinationsGivenValues(g, attrs, failures);
		} catch (IOException e) {
			throw new ExtAttrException(e);
		} catch (SQLException e) {
			throw new ExtAttrException(e);
		}
	}

	/**
	 * For each of the named files, returns the single value of each specified attribute
	 * @param files files to be checked
	 * @return map from each file to a map from attribute name to value
	 * @throws IOException
	 * @throws NoUniqueValueException
	 * @throws ExtAttrConversionException
	 */
	public Map<File,List<ExtAttrValue>> getValuesForFiles()
	throws IOException,SQLException {
		final Map<File,List<ExtAttrValue>> values = new LinkedHashMap<File,List<ExtAttrValue>>();    
		for (final Map.Entry<File,Map<DicomAttributeIndex,String>> fme
				: store.getValuesForFilesMatching(getDefs().getNativeAttrs(), context).entrySet()) {
			final List<ExtAttrValue> fvs = new ArrayList<ExtAttrValue>();
			values.put(fme.getKey(), fvs);
			for (final ExtAttrDef<DicomAttributeIndex,String> ea : getDefs()) {
				try {
					fvs.add(ea.convert(fme.getValue()));
				} catch (ConversionFailureException e) {
					if (ea instanceof Optional) {
						// no problem for this attribute to be undefined
					} else {
						// TODO: export this failure
						final StringBuilder sb = new StringBuilder("Unable to build attribute ");
						sb.append(ea).append(" from file ").append(fme.getKey());
						logger.warn(sb.toString(), e);
					}
				}
			}
		}
		return values;
	}
}
