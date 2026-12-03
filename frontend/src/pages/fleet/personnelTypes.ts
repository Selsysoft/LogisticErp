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
  /** DA-19: yurt dışı seferde zorunlu; ülke listesi boşsa tüm yurt dışı. */
  requiredInternational?: boolean;
  /** Virgülle ayrılmış ISO alfa-2 kodları (ör. "DE,AT"); {@code null} tüm ülkeler. */
  internationalCountries?: string | null;
}

/** Belge tipi ülke seçimi: firmanın sık gittiği ülkeler (DA-19). */
export const INTL_COUNTRIES = [
  "DE",
  "AT",
  "NL",
  "BE",
  "FR",
  "IT",
  "ES",
  "PL",
  "CZ",
  "HU",
  "RO",
  "BG",
  "GR",
  "GE",
  "AZ",
  "IR",
  "IQ",
  "RU",
  "UA",
  "KZ",
] as const;

/** DA-20b P5b: yakıt/istasyon ülkesi — Türkiye + sık gidilen ülkeler. */
export const FUEL_COUNTRIES = ["TR", ...INTL_COUNTRIES] as const;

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
