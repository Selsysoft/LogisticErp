import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../api/client";
import { PersonnelDocumentType } from "./personnelTypes";

/** Personel belge tipleri (ada göre). `activeOnly=false` etkin olmayanları da getirir. */
export function useDocumentTypes(activeOnly = true) {
  return useQuery({
    queryKey: ["fleet", "personnel-document-types", activeOnly],
    queryFn: () =>
      apiGet<PersonnelDocumentType[]>(`/fleet/personnel-document-types?activeOnly=${activeOnly}`),
  });
}

/** Belge tipi kodu → adı; bilinmeyen kod olduğu gibi kalır. */
export function documentTypeNames(
  codes: string[],
  types: PersonnelDocumentType[] | undefined,
): string[] {
  return codes.map((code) => types?.find((type) => type.code === code)?.name ?? code);
}
