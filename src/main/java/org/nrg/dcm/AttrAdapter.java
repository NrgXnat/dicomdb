/*
 * $Id: AttrAdapter.java,v 1.4 2008/04/29 21:05:41 karchie Exp $
 * Copyright (c) 2006,2008 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.lang.String;

import org.dcm4che2.util.TagUtils;

import org.nrg.attr.AbstractAttrAdapter;
import org.nrg.attr.ExtAttrDef;
import org.nrg.attr.ExtAttrException;
import org.nrg.attr.ExtAttrValue;
import org.nrg.attr.NoUniqueValueException;
import org.nrg.attr.ReadableAttrDefSet;
import org.nrg.attr.ConversionFailureException;

/**
 * For a given FileSet, generates external attributes from the corresponding
 * DICOM fields.
 * 
 * @author Kevin A. Archie <karchie@npg.wustl.edu>
 * @version $Revision: 1.4 $
 *
 */
public class AttrAdapter extends AbstractAttrAdapter<Integer,String> {
  private final FileSet fs;

  /**
   * Creates a new attribute adapter for the given FileSet
   * @param fs DICOM FileSet
   * @param attrs AttributeSets for conversion
   */
  public AttrAdapter(final FileSet fs, final ReadableAttrDefSet<Integer,String>...attrs) {
    super(new AttrDefSet(), attrs);
    this.fs = fs;
  }

  /*
   * (non-Javadoc)
   * @see org.nrg.attr.AbstractAttrAdapter#getUniqueCombinationsGivenValues(java.util.Map, java.util.Collection)
   */
  @Override
  public Collection<Map<Integer,String>>
  getUniqueCombinationsGivenValues(final Map<Integer,String> given,
      final Collection<Integer> attrs)
      throws ExtAttrException {
    try {
      return fs.getUniqueCombinationsGivenValues(given,attrs);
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
  public Map<File,List<ExtAttrValue>> getValuesForFiles(final File...files)
  throws IOException,NoUniqueValueException,ConversionFailureException,SQLException {
    final Map<File,List<ExtAttrValue>> values =
      new HashMap<File,List<ExtAttrValue>>();

    final Collection<Integer> tags = getDefs().getNativeAttrs();
    try {
      fs.fillCache(tags);

      for (final File file : files) {
        values.put(file, new LinkedList<ExtAttrValue>());
        for (final ExtAttrDef<Integer,String> ea : getDefs()) {
          final Set<File> thisFile = new HashSet<File>();
          thisFile.add(file);
          final Map<Integer,Set<String>> dcmVals = fs.getUniqueValuesFromFiles(thisFile, tags);

          final Map<Integer,String> singDcmVals = new HashMap<Integer,String>();
          for (final int tag : dcmVals.keySet()) {
            final String[] vals = dcmVals.get(tag).toArray(new String[0]);
            switch (vals.length) {
            case 0:
              if (ea.isRequired()) {	// okay to be missing an attribute if it's not required
                throw new NoUniqueValueException(ea.getName(),
                    new String[]{"no value for DICOM attribute " + TagUtils.toString(tag)});
              }
              break;

            case 1:
              singDcmVals.put(tag, vals[0]);
              break;

            default:
              throw new NoUniqueValueException(ea.getName(),
                  new String[]{"multiple values for DICOM attribute " + TagUtils.toString(tag)});
            }
          }
          try {
            values.get(file).add(ea.convert(singDcmVals));
          } catch (ConversionFailureException e) {
            if (ea.isRequired()) { throw e; }	// if not required, ignore the failure.
          }
        }
      }
    } catch (ConversionFailureException e) {
      final Set<String> failedAttrs = new HashSet<String>();
      for (final ExtAttrDef<Integer,String> ea : getDefs()) {
        if (ea.getAttrs().contains(e.getAttr()))
          failedAttrs.add(ea.getName());
      }
      throw new ConversionFailureException(e, failedAttrs.toArray(new String[0]));
    }

    return values;
  }
}
