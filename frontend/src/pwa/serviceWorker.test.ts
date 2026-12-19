// @vitest-environment jsdom
import { beforeEach, describe, expect, it, vi } from "vitest";
import { applyUpdate, registerServiceWorker, usePwaUpdate } from "./serviceWorker";

class FakeWorker extends EventTarget {
  state = "installing";
  messages: unknown[] = [];
  postMessage(message: unknown) {
    this.messages.push(message);
  }
  install() {
    this.state = "installed";
    this.dispatchEvent(new Event("statechange"));
  }
}

class FakeRegistration extends EventTarget {
  waiting: FakeWorker | null = null;
  installing: FakeWorker | null = null;
  update = vi.fn(async () => undefined);
  found(worker: FakeWorker) {
    this.installing = worker;
    this.dispatchEvent(new Event("updatefound"));
  }
}

class FakeContainer extends EventTarget {
  controller: object | null;
  registration = new FakeRegistration();
  constructor(controlled: boolean) {
    super();
    this.controller = controlled ? {} : null;
  }
  register = vi.fn(async () => this.registration);
}

function setup(controlled: boolean) {
  const container = new FakeContainer(controlled);
  const reload = vi.fn();
  return {
    container,
    reload,
    start: () =>
      registerServiceWorker({
        container: container as unknown as ServiceWorkerContainer,
        reload,
        checkMillis: null,
      }),
  };
}

beforeEach(() => {
  usePwaUpdate.setState({ waiting: null });
});

describe("yeni sürüm bildirimi (SFR-F01-002)", () => {
  it("yönetilen sayfada kurulan yeni sürüm bekletilir, onayla devralınır ve bir kez yenilenir", async () => {
    const { container, reload, start } = setup(true);
    await start();
    const worker = new FakeWorker();
    container.registration.found(worker);
    expect(usePwaUpdate.getState().waiting).toBeNull();
    worker.install();
    expect(usePwaUpdate.getState().waiting).toBe(worker);

    applyUpdate();
    expect(worker.messages).toEqual([{ type: "SKIP_WAITING" }]);
    container.dispatchEvent(new Event("controllerchange"));
    container.dispatchEvent(new Event("controllerchange"));
    expect(reload).toHaveBeenCalledTimes(1);
  });

  it("açılışta zaten bekleyen sürüm hemen sunulur", async () => {
    const { container, start } = setup(true);
    const worker = new FakeWorker();
    worker.state = "installed";
    container.registration.waiting = worker;
    await start();
    expect(usePwaUpdate.getState().waiting).toBe(worker);
  });

  it("ilk kurulumda bildirim yok ve devralma sayfayı yenilemez", async () => {
    const { container, reload, start } = setup(false);
    await start();
    const worker = new FakeWorker();
    container.registration.found(worker);
    worker.install();
    expect(usePwaUpdate.getState().waiting).toBeNull();
    container.dispatchEvent(new Event("controllerchange"));
    expect(reload).not.toHaveBeenCalled();
  });
});
