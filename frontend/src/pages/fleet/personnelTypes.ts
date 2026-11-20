// DA-2 (2.4, 2.9, 2.10): personel belge tipi, sürücü belgesi, kişisel veri.

export interface PersonnelDocumentType {
  id: string;
  code: string;
  name: string;
  hasExpiry: boolean;
  warningDays: number;
  required: boolean;
  driverOnly: boolean;
  active: boolean;
}

export interface DriverDocument {
  id: string;
  driverId: string;
  documentTypeId: string;
  documentTypeCode: string;
  documentTypeName: string;
  number: string | null;
  issuedOn: string | null;
  expiresOn: string | null;
  note: string | null;
}

/** FLEET_EDIT ister; her okuma denetim olayı yazar. */
export interface DriverPersonalData {
  driverId: string;
  nationalId: string | null;
  address: string | null;
}
