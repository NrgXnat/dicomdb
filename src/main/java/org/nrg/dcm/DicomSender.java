/*
 * $Id: DicomSender.java,v 1.2 2007/04/03 04:27:19 karchie Exp $
 * 
 * Adapted from DcmSnd
 * 
 * * ***** BEGIN LICENSE BLOCK *****
 * Version: MPL 1.1/GPL 2.0/LGPL 2.1
 *
 * The contents of this file are subject to the Mozilla Public License Version
 * 1.1 (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 * http://www.mozilla.org/MPL/
 *
 * Software distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTY OF ANY KIND, either express or implied. See the License
 * for the specific language governing rights and limitations under the
 * License.
 *
 * The Original Code is part of dcm4che, an implementation of DICOM(TM) in
 * Java(TM), hosted at http://sourceforge.net/projects/dcm4che.
 *
 * The Initial Developer of the Original Code is
 * Gunter Zeilinger, Huetteldorferstr. 24/10, 1150 Vienna/Austria/Europe.
 * Portions created by the Initial Developer are Copyright (C) 2002-2005
 * the Initial Developer. All Rights Reserved.
 *
 * Contributor(s):
 * Gunter Zeilinger <gunterze@gmail.com>
 * Kevin Archie <karchie@npg.wustl.edu>
 *
 * Alternatively, the contents of this file may be used under the terms of
 * either the GNU General Public License Version 2 or later (the "GPL"), or
 * the GNU Lesser General Public License Version 2.1 or later (the "LGPL"),
 * in which case the provisions of the GPL or the LGPL are applicable instead
 * of those above. If you wish to allow use of your version of this file only
 * under the terms of either the GPL or the LGPL, and not to allow others to
 * use your version of this file under the terms of the MPL, indicate your
 * decision by deleting the provisions above and replace them with the notice
 * and other provisions required by the GPL or the LGPL. If you do not delete
 * the provisions above, a recipient may use your version of this file under
 * the terms of any one of the MPL, the GPL or the LGPL.
 *
 * ***** END LICENSE BLOCK ***** */
package org.nrg.dcm;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.HashSet;

import org.dcm4che2.data.DicomObject;
import org.dcm4che2.data.Tag;
import org.dcm4che2.data.UID;

import org.dcm4che2.net.ConfigurationException;
import org.dcm4che2.net.Association;
import org.dcm4che2.net.Device;
import org.dcm4che2.net.DataWriterAdapter;
import org.dcm4che2.net.NewThreadExecutor;
import org.dcm4che2.net.NetworkApplicationEntity;
import org.dcm4che2.net.NetworkConnection;
import org.dcm4che2.net.DimseRSPHandler;
import org.dcm4che2.net.TransferCapability;

import org.apache.log4j.Logger;

/**
 * @author Kevin A. Archie <karchie@npg.wustl.edu>
 * Minimal DICOM Storage Service SCU
 */
public class DicomSender {
  // these three arrays lifted from DcmSnd
  private static final String[] IVLE_TS = { 
    UID.ImplicitVRLittleEndian,
    UID.ExplicitVRLittleEndian, 
    UID.ExplicitVRBigEndian,
  };

  private static final String[] EVLE_TS = {
    UID.ExplicitVRLittleEndian,
    UID.ImplicitVRLittleEndian,
    UID.ExplicitVRBigEndian, 
  };

  private static final String[] EVBE_TS = { 
    UID.ExplicitVRBigEndian,
    UID.ExplicitVRLittleEndian, 
    UID.ImplicitVRLittleEndian, 
  };
  
  
  private static final Logger logger = Logger.getLogger(DicomSender.class);

  private final Device device;
  private final NetworkApplicationEntity ae;
  private final NetworkApplicationEntity rae;
  private final Association assoc;
  private final String tsuids[];
  
  private final int priority = 0;

  public DicomSender(final String localAE, final TransferCapability[] tcs,
      final String host, final String port, final String remoteAE)
      throws ConfigurationException,IOException {

    final NetworkConnection conn = new NetworkConnection();
    
    ae = new NetworkApplicationEntity();
    ae.setAETitle(localAE);
    ae.setNetworkConnection(conn);
    ae.setAssociationInitiator(true);
    ae.setTransferCapability(tcs);

    device = new Device("DicomSender");
    device.setNetworkApplicationEntity(ae);
    device.setNetworkConnection(conn);
    
    final NetworkConnection rconn = new NetworkConnection();
    rconn.setHostname(host);
    rconn.setPort(Integer.parseInt(port));

    rae = new NetworkApplicationEntity();
    rae.setAETitle(remoteAE);
    rae.setNetworkConnection(rconn);
    rae.setAssociationAcceptor(true);

    final Set<String> ttsuids = new HashSet<String>();
    for (TransferCapability tc : tcs)
      if (tc.isSCU())
        ttsuids.addAll(Arrays.asList(tc.getTransferSyntax()));
    tsuids = ttsuids.toArray(new String[0]);
    
    try {
      assoc = ae.connect(rae, new NewThreadExecutor("DicomSender"));
    } catch (InterruptedException e) {
      logger.error("connect interrupted: " + e.getMessage());
      throw new IOException("InterruptedException: " + e.getMessage());
    }
  }

  /**
   * Lifted from DcmSnd
   * @param available
   * @param tsuid
   * @return
   */
  private String selectTransferSyntax(String[] available, String tsuid) {
    if (UID.ImplicitVRLittleEndian.equals(tsuid))
      return selectTransferSyntax(available, IVLE_TS);
    if (UID.ExplicitVRLittleEndian.equals(tsuid))
      return selectTransferSyntax(available, EVLE_TS);
    if (UID.ExplicitVRBigEndian.equals(tsuid))
      return selectTransferSyntax(available, EVBE_TS);
    return tsuid;
  }

  /**
   * Lifted from DcmSnd
   * @param available
   * @param tsuids
   * @return
   */
  private String selectTransferSyntax(String[] available, String[] tsuids) {
    for (int i = 0; i < tsuids.length; i++)
      for (int j = 0; j < available.length; j++)
        if (available[j].equals(tsuids[i]))
          return available[j];
    return null;
  }


  public void send(final DicomObject o, String tsuid) throws IOException {
    // TODO: error checking
    final String cuid = o.getString(Tag.SOPClassUID);
    final String iuid = o.getString(Tag.SOPInstanceUID);
    
    // TODO: select transfer syntax
    tsuid = selectTransferSyntax(tsuids, tsuid);

    final DimseRSPHandler rsph = new DimseRSPHandler() {
      @Override
      public void onDimseRSP(Association as, DicomObject cmd, DicomObject data) {
        DicomSender.this.onDimseRSP(as, cmd, data);
      }
    };
    
    try {
      assoc.cstore(cuid, iuid, priority, new DataWriterAdapter(o), tsuid, rsph);
      assoc.waitForDimseRSP();
    } catch (InterruptedException e) {
      logger.error("send interrupted: " + e.getMessage());
    }
  }

  public void close() {
    try {
      assoc.release(false);
    } catch (InterruptedException e) {
      logger.warn("release interrupted: " + e.getMessage());
    }
  }
  
  public void abort() {
    assoc.abort();
  }
  
  // TODO: clean this up
  private void onDimseRSP(final Association as, final DicomObject cmd, final DicomObject data) {
    final int status = cmd.getInt(Tag.Status);
    switch(status)
    {
    case 0:
      break;
    case 0xB000:
    case 0xB006:
    case 0xB007:
      logger.warn(String.format("received RSP with status 0x%1$04x", status));
      break;
    default:
      logger.warn(String.format("received RSP with status 0x%1$04x", status));
      break;
    }

  }
}
