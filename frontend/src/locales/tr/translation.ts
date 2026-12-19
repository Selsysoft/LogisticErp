// "translation" (varsayılan) ad alanı: modül parçaları tek anahtar ağacında birleşir.
// Anahtar ağacı eski tek dosya i18n.ts ile birebir aynıdır; t("finance.title") gibi çağrılar değişmez.
import account from "./account";
import accounting from "./accounting";
import paymentInstructions from "./paymentInstructions";
import reportSubscriptions from "./reportSubscriptions";
import alerts from "./alerts";
import approvals from "./approvals";
import assets from "./assets";
import audit from "./audit";
import bulkInvoice from "./bulkInvoice";
import common from "./common";
import completeness from "./completeness";
import costs from "./costs";
import crm from "./crm";
import crmImport from "./crmImport";
import customs from "./customs";
import dailyRates from "./dailyRates";
import chat from "./chat";
import driver from "./driver";
import driverSelf from "./driverSelf";
import error from "./error";
import finance from "./finance";
import fleet from "./fleet";
import forbidden from "./forbidden";
import forgot from "./forgot";
import fuel from "./fuel";
import home from "./home";
import incidents from "./incidents";
import integrations from "./integrations";
import legTransport from "./legTransport";
import login from "./login";
import managementReports from "./managementReports";
import maintenance from "./maintenance";
import moduleTexts from "./module";
import nav from "./nav";
import notFound from "./notFound";
import operations from "./operations";
import permissions from "./permissions";
import payroll from "./payroll";
import perDiem from "./perDiem";
import personnelCard from "./personnelCard";
import reports from "./reports";
import reportsExt from "./reportsExt";
import roles from "./roles";
import saas from "./saas";
import salary from "./salary";
import setPassword from "./setPassword";
import shipmentMovements from "./shipmentMovements";
import subscription from "./subscription";
import tours from "./tours";
import tracking from "./tracking";
import trackingProviders from "./trackingProviders";
import fleetMap from "./fleetMap";
import users from "./users";
import vehicleLedger from "./vehicleLedger";
import vehicleStatus from "./vehicleStatus";
import warehouse from "./warehouse";

export default {
  appName: "ZTO Lojistik",
  common,
  nav,
  home,
  module: moduleTexts,
  login,
  tracking,
  forgot,
  setPassword,
  users,
  roles,
  permissions,
  audit,
  account,
  accounting,
  paymentInstructions,
  reportSubscriptions,
  finance,
  crm,
  operations,
  chat,
  driver,
  subscription,
  saas,
  reports,
  integrations,
  customs,
  warehouse,
  fleet,
  forbidden,
  notFound,
  error,
  // P4b-F0: Paket 4b kartlarının boş ad alanları (F4: costs, F3: driverSelf).
  costs,
  driverSelf,
  // P5-F0: Paket 5 kartlarının ad alanları.
  personnelCard,
  dailyRates,
  completeness,
  crmImport,
  // P6-F0: Paket 6 kartlarının ad alanları.
  bulkInvoice,
  approvals,
  vehicleStatus,
  shipmentMovements,
  legTransport,
  // P7-F0: Paket 7 (filo yakıt, bakım, ceza/hasar, demirbaş, araç hesabı) ad alanları.
  fuel,
  maintenance,
  incidents,
  assets,
  vehicleLedger,
  // P8-F0: Paket 8 (maaş tanımı, maaş hesapla, harcırah, yeni raporlar) ad alanları.
  salary,
  payroll,
  perDiem,
  reportsExt,
  // P11-B56: yönetim raporları (R.11 … R.74).
  managementReports,
  // Paket 15: uyarı merkezi.
  alerts,
  // Paket 17 K12: "Sefer Hesabı" tur kartı.
  tours,
  // DA-21a: araç takip sağlayıcıları.
  trackingProviders,
  // DA-21b: filo haritası.
  fleetMap,
};
