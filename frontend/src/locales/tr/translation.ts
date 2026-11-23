// "translation" (varsayılan) ad alanı: modül parçaları tek anahtar ağacında birleşir.
// Anahtar ağacı eski tek dosya i18n.ts ile birebir aynıdır; t("finance.title") gibi çağrılar değişmez.
import account from "./account";
import approvals from "./approvals";
import audit from "./audit";
import bulkInvoice from "./bulkInvoice";
import common from "./common";
import completeness from "./completeness";
import costs from "./costs";
import crm from "./crm";
import crmImport from "./crmImport";
import customs from "./customs";
import dailyRates from "./dailyRates";
import driver from "./driver";
import driverSelf from "./driverSelf";
import error from "./error";
import finance from "./finance";
import fleet from "./fleet";
import forbidden from "./forbidden";
import forgot from "./forgot";
import home from "./home";
import integrations from "./integrations";
import legTransport from "./legTransport";
import login from "./login";
import moduleTexts from "./module";
import nav from "./nav";
import notFound from "./notFound";
import operations from "./operations";
import permissions from "./permissions";
import personnelCard from "./personnelCard";
import reports from "./reports";
import roles from "./roles";
import saas from "./saas";
import setPassword from "./setPassword";
import shipmentMovements from "./shipmentMovements";
import subscription from "./subscription";
import tracking from "./tracking";
import users from "./users";
import vehicleStatus from "./vehicleStatus";
import warehouse from "./warehouse";

export default {
  appName: "Blackrose Nakliye",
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
  finance,
  crm,
  operations,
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
};
