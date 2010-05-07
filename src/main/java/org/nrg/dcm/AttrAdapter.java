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
public class AttrAdapter extends AbstractAttrAdapter<Integer,String> {
  private static final Map<Integer,String> EMPTY_CONTEXT = Collections.emptyMap();
  
  private final Logger logger = LoggerFactory.getLogger(AttrAdapter.class);
  private final DicomMetadataStore store;
  private final Map<Integer,String> context;
  
  public AttrAdapter(final DicomMetadataStore store, final Map<Integer,String> context,
      final ReadableAttrDefSet<Integer,String>...attrs) {
    super(new AttrDefSet(), attrs);
    this.store = store;
    this.context = Collections.unmodifiableMap(new LinkedHashMap<Integer,String>(context));
  }
  
  /**
   * Creates a new attribute adapter for the given FileSet
   * @param store DICOM FileSet
   * @param attrs AttributeSets for conversion
   */
  public AttrAdapter(final DicomMetadataStore fs, final ReadableAttrDefSet<Integer,String>...attrs) {
    this(fs, EMPTY_CONTEXT, attrs);
  }

  public Collection<Map<Integer,String>>
  getUniqueCombinationsGivenValues(final Map<Integer,String> given,
      final Collection<Integer> attrs,
      final Map<Integer,ConversionFailureException> failures)
      throws ExtAttrException {
    try {
      final Map<Integer,String> g = new LinkedHashMap<Integer,String>(context);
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
    for (final Map.Entry<File,Map<Integer,String>> fme
        : store.getValuesForFilesMatching(getDefs().getNativeAttrs(), context).entrySet()) {
      final List<ExtAttrValue> fvs = new ArrayList<ExtAttrValue>();
      values.put(fme.getKey(), fvs);
      for (final ExtAttrDef<Integer,String> ea : getDefs()) {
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
//  public Map<File,List<ExtAttrValue>> getValuesForFiles(final File...files)
//      throws IOException,SQLException {
//    final Map<File,List<ExtAttrValue>> values =
//      new HashMap<File,List<ExtAttrValue>>();
//
//    final Map<Integer,ConversionFailureException> failedDICOM = new LinkedHashMap<Integer,ConversionFailureException>();
//    final Collection<Integer> tags = getDefs().getNativeAttrs();
//
//    for (final File file : files) {
//      values.put(file, new LinkedList<ExtAttrValue>());
//      ATTRS: for (final ExtAttrDef<Integer,String> ea : getDefs()) {
//        final Set<File> thisFile = new HashSet<File>();
//        thisFile.add(file);
//        final Map<Integer,Set<String>> dcmVals = store.getUniqueValuesFromFiles(thisFile, tags, failedDICOM);
//
//        final Map<Integer,String> singDcmVals = new HashMap<Integer,String>();
//        for (final int tag : dcmVals.keySet()) {
//          final Iterator<String> valsi = dcmVals.get(tag).iterator();
//          if (!valsi.hasNext()) {
//            if (ea.requires(tag)) {
//              // TODO: export this failure
//              if (logger.isInfoEnabled()) {
//                final StringBuilder sb = new StringBuilder("DICOM attribute ");
//                sb.append(TagUtils.toString(tag));
//                sb.append(" is missing in ").append(file);
//                sb.append("; required for ").append(ea);
//                logger.info(sb);
//              }
//             continue ATTRS;
//            }
//          } else {
//            final String val = valsi.next();
//            if (valsi.hasNext()) {
//              throw new RuntimeException("multiple DICOM attribute values in single file?");
//            } else {
//              singDcmVals.put(tag, val);
//            }
//          }
//        }
//        try {
//          values.get(file).add(ea.convert(singDcmVals));
//        } catch (ConversionFailureException e) {
//          if (ea instanceof Optional) {
//            // no problem, just skip it
//          } else {
//            // TODO: export this failure
//            final StringBuilder sb = new StringBuilder("Unable to build attribute ");
//            sb.append(ea).append(" from file ").append(file);
//            logger.warn(sb, e);
//          }
//        }
//      }
//    }
//
//    //    } catch (ConversionFailureException e) {
//    //      final Set<String> failedAttrs = new HashSet<String>();
//    //      for (final ExtAttrDef<Integer,String> ea : getDefs()) {
//    //        if (ea.getAttrs().contains(e.getAttr()))
//    //          failedAttrs.add(ea.getName());
//    //      }
//    //      throw new ConversionFailureException(e, failedAttrs.toArray(new String[0]));
//    //    }
//
//    return values;
//  }
}
