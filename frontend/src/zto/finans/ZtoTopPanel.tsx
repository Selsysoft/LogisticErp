import { ReactNode, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { useAuthStore } from "../../auth/authStore";
import { useBranchTree } from "../branch/branchTree";

const INDUSTRY_STYLE = { color: "#007bff" } as const;
const BRANCH_STYLE = { color: "#0056b3", textDecoration: "none" } as const;
const WORKPLACE_STYLE = { color: "#007bff" } as const;

const SELECT_BASE_STYLE = {
  border: "1px solid transparent",
  background: "transparent",
  borderRadius: 6,
  padding: "1px 4px",
  cursor: "pointer",
  maxWidth: "100%",
  fontWeight: 700,
} as const;

interface ZtoTopPanelProps {
  title: ReactNode;
  subtitle?: ReactNode;
  /** Varsayılan "fas fa-user-tie". */
  icon?: string;
  /** Seçili şube/il; boşsa "Tüm Şubeler". */
  branchName?: string;
  /** Seçili iş yeri; boşsa "Tüm İş Yerleri". */
  workPlaceName?: string;
  /** Seçilebilir şube grubu (il) kimliği; verilirse üst şeritte şube seçici açılır. */
  branchGroupId?: string;
  onBranchGroupChange?: (groupId: string) => void;
  /** Seçilebilir iş yeri kimliği; verilirse üst şeritte iş yeri seçici açılır. */
  workPlaceId?: string;
  onWorkPlaceChange?: (branchId: string) => void;
}

/**
 * Finans paneli üst şeridi (AllTransactions.cshtml:1160-1196, kaynağı customeraccounts/index başlığı):
 * sayfa başlığı + alt yazı, şube/iş yeri bilgisi (etkileşimli seçici), karşılama kutusu. Stiller
 * styles/pages/all-transactions.css (.at-top-panel). ZTO'daki 👋 ve marka adı alınmadı.
 */
export function ZtoTopPanel({
  title,
  subtitle,
  icon = "fas fa-user-tie",
  branchName,
  workPlaceName,
  branchGroupId = "",
  onBranchGroupChange,
  workPlaceId = "",
  onWorkPlaceChange,
}: ZtoTopPanelProps) {
  const { t } = useTranslation("ztoFinans");
  const fullName = useAuthStore((state) => state.me?.fullName ?? "");
  const interactive = Boolean(onBranchGroupChange || onWorkPlaceChange);
  const tree = useBranchTree("all", false);

  const { groups, workPlaces } = useMemo(() => {
    const companies = Array.isArray(tree.data) ? tree.data : [];
    const groupMap = new Map<string, string>();
    const branchList: { id: string; name: string; groupKey: string }[] = [];
    for (const company of companies) {
      for (const group of company.groups ?? []) {
        const gKey = group.groupId ?? "__other__";
        if (group.branches.length > 0 && !groupMap.has(gKey)) {
          groupMap.set(gKey, group.groupName);
        }
        for (const branch of group.branches ?? []) {
          branchList.push({ id: branch.id, name: branch.name, groupKey: gKey });
        }
      }
    }
    const filteredBranches = branchGroupId
      ? branchList.filter((b) => b.groupKey === branchGroupId)
      : branchList;
    return {
      groups: [...groupMap.entries()].map(([id, name]) => ({ id, name })),
      workPlaces: filteredBranches,
    };
  }, [tree.data, branchGroupId]);

  return (
    <div className="row at-top-panel">
      <div className="col-md-7">
        <div className="content page-header-modern">
          <h6>
            <i className={icon} aria-hidden="true" /> <b>{title}</b>
          </h6>
          {subtitle && <p className="page-subtitle">{subtitle}</p>}
          <hr />
        </div>
      </div>
      <div className="col-md-2">
        <div className="mt-2">
          <div className="d-flex justify-content-between align-items-start">
            <div className="mr-2">
              <i className="fas fa-industry fa-2x" style={INDUSTRY_STYLE} aria-hidden="true" />
            </div>
            <div className="text-right flex-grow-1" style={{ minWidth: 0 }}>
              {interactive && onBranchGroupChange ? (
                <div className="d-flex align-items-center justify-content-end mb-1">
                  <i
                    className="fas fa-map-marker-alt mr-1"
                    style={BRANCH_STYLE}
                    aria-hidden="true"
                  />
                  <select
                    aria-label={t("common.allBranches")}
                    className="font-weight-bold"
                    style={{ ...SELECT_BASE_STYLE, ...BRANCH_STYLE, fontSize: 13 }}
                    value={branchGroupId}
                    onChange={(event) => onBranchGroupChange(event.target.value)}
                  >
                    <option value="">{branchName || t("common.allBranches")}</option>
                    {groups.map((g) => (
                      <option key={g.id} value={g.id}>
                        {g.name}
                      </option>
                    ))}
                  </select>
                </div>
              ) : (
                <span className="d-block mb-1 font-weight-bold" style={BRANCH_STYLE}>
                  <i className="fas fa-map-marker-alt mr-1" aria-hidden="true" />{" "}
                  {branchName || t("common.allBranches")}
                </span>
              )}
              {interactive && onWorkPlaceChange ? (
                <div className="d-flex align-items-center justify-content-end">
                  <i className="fas fa-globe mr-1" style={WORKPLACE_STYLE} aria-hidden="true" />
                  <select
                    aria-label={t("common.allWorkPlaces")}
                    className="font-weight-bold"
                    style={{ ...SELECT_BASE_STYLE, ...WORKPLACE_STYLE, fontSize: 11.5 }}
                    value={workPlaceId}
                    onChange={(event) => onWorkPlaceChange(event.target.value)}
                  >
                    <option value="">{workPlaceName || t("common.allWorkPlaces")}</option>
                    {workPlaces.map((b) => (
                      <option key={b.id} value={b.id}>
                        {b.name}
                      </option>
                    ))}
                  </select>
                </div>
              ) : (
                <small className="d-block font-weight-bold" style={WORKPLACE_STYLE}>
                  <i className="fas fa-globe mr-1" aria-hidden="true" />{" "}
                  {workPlaceName || t("common.allWorkPlaces")}
                </small>
              )}
            </div>
          </div>
          <hr />
        </div>
      </div>
      <div className="col-md-3">
        <div className="welcome">
          <div className="welcome-content">
            {t("common.hello")},{" "}
            <b>
              {fullName} ({t("common.financeRole")})
            </b>
          </div>
          <div className="welcome-content lower-opacity">{t("common.welcomeBack")}</div>
        </div>
      </div>
    </div>
  );
}
