/**
 * Copyright (c) 2009,2010 Washington University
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
import org.nrg.progress.ProgressMonitorI;

import com.google.common.collect.SetMultimap;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public interface DicomMetadataStore {
	void add(File f, DicomObject o) throws IOException,SQLException;
	void add(Iterable<File> files, ProgressMonitorI pm) throws IOException,SQLException;
	void add(Iterable<File> files) throws IOException,SQLException;

	void dispose();

	Set<File> getDataFiles() throws SQLException;
	Set<File> getFilesForValues(Map<DicomAttributeIndex,String> values, Map<DicomAttributeIndex,ConversionFailureException> failed)
	throws IOException,SQLException;

	int getSize() throws SQLException;

	TransferCapability[] getTransferCapabilities(String role, Map<DicomAttributeIndex,String> constraints) throws SQLException;

	Set<Map<DicomAttributeIndex,String>> getUniqueCombinations(Collection<DicomAttributeIndex> tags,
			Map<DicomAttributeIndex,ConversionFailureException> failed)
			throws IOException,SQLException;

	Set<Map<DicomAttributeIndex,String>> getUniqueCombinationsGivenValues(
			Map<DicomAttributeIndex,String> given, Collection<DicomAttributeIndex> requested,
			Map<DicomAttributeIndex,ConversionFailureException> failed)
			throws IOException,SQLException;

	Set<String> getUniqueValues(DicomAttributeIndex index)
	throws ConversionFailureException,IOException,SQLException;

	SetMultimap<DicomAttributeIndex,String> getUniqueValues(Collection<DicomAttributeIndex> tags,
			Map<DicomAttributeIndex,ConversionFailureException> failed)
			throws IOException,SQLException;

	SetMultimap<DicomAttributeIndex,String> getUniqueValuesGiven(Map<DicomAttributeIndex,String> given,
			Collection<DicomAttributeIndex> requested, Map<DicomAttributeIndex,ConversionFailureException> failed)
			throws IOException,SQLException;

	Map<File,Map<DicomAttributeIndex,String>> getValuesForFilesMatching(Collection<DicomAttributeIndex> tags,
			Map<DicomAttributeIndex,String> constraints) throws SQLException;

	void remove(Iterable<File> files) throws SQLException;
	void remove(Map<DicomAttributeIndex,String> constraints) throws SQLException;

	interface Operator {
		Set<DicomAttributeIndex> getTags();
		void operate(ResultSet rs, File f, Map<DicomAttributeIndex,String> values) throws Exception;
	}
}
