/**
 * Copyright (c) 2009 Washington University
 */
package org.nrg.dcm;

import java.io.File;
import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

import org.dcm4che2.data.DicomObject;
import org.dcm4che2.net.TransferCapability;
import org.nrg.attr.ConversionFailureException;

/**
 * @author Kevin A. Archie <karchie@npg.wustl.edu>
 *
 */
public interface DicomMetadataStore {
  void add(File f, DicomObject o) throws IOException,SQLException;
  void add(Iterable<File> files, ProgressMonitorI pm) throws IOException,SQLException;
  void add(Iterable<File> files) throws IOException,SQLException;
  
  void dispose();
  
  Set<File> getDataFiles() throws SQLException;
  Set<File> getFilesForValues(Map<Integer, String> values, Map<Integer,ConversionFailureException> failed)
  throws IOException,SQLException;
  
  int getSize() throws SQLException;
  
  TransferCapability[] getTransferCapabilities(String role, Map<Integer,String> constraints) throws SQLException;

  Set<Map<Integer,String>> getUniqueCombinations(Collection<Integer> tags,
      Map<Integer,ConversionFailureException> failed)
      throws IOException,SQLException;
  
  Set<Map<Integer,String>> getUniqueCombinationsGivenValues(
      Map<Integer,String> given, Collection<Integer> requested,
      Map<Integer,ConversionFailureException> failed)
      throws IOException,SQLException;

  Set<String> getUniqueValues(int tag)
  throws ConversionFailureException,IOException,SQLException;

  Map<Integer,Set<String>> getUniqueValues(Collection<Integer> tags,
      Map<Integer,ConversionFailureException> failed)
      throws IOException,SQLException;
  
  Map<Integer,Set<String>> getUniqueValuesGiven(Map<Integer,String> given,
		  Collection<Integer> requested, Map<Integer,ConversionFailureException> failed)
		  throws IOException,SQLException;
  
  Map<File,Map<Integer,String>> getValuesForFilesMatching(Collection<Integer> tags,
      Map<Integer,String> constraints) throws SQLException;
  
  void remove(Iterable<File> files) throws SQLException;
  void remove(Map<Integer,String> constraints) throws SQLException;
  
  interface Operator {
	  Set<Integer> getTags();
	  void operate(ResultSet rs, File f, Map<Integer,String> values) throws Exception;
  }
}
