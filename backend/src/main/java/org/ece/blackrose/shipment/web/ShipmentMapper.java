package org.ece.blackrose.shipment.web;

import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.ProofOfDelivery;
import org.ece.blackrose.shipment.domain.ShipmentChangeLog;
import org.ece.blackrose.shipment.domain.ShipmentEvent;
import org.ece.blackrose.shipment.web.ShipmentDtos.ChangeLogResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.EventResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.InvoiceResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.PodResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface ShipmentMapper {

  EventResponse toResponse(ShipmentEvent event);

  PodResponse toResponse(ProofOfDelivery pod);

  @Mapping(target = "riskWarning", ignore = true)
  // Record'daki withRiskWarning wither'ını MapStruct akıcı ayarlayıcı sanır.
  @Mapping(target = "withRiskWarning", ignore = true)
  InvoiceResponse toResponse(FreightInvoice invoice);

  ChangeLogResponse toResponse(ShipmentChangeLog log);
}
