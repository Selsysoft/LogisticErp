import { describe, expect, it } from "vitest";
import { detectDevice } from "./device";

const IPHONE_16_4 =
  "Mozilla/5.0 (iPhone; CPU iPhone OS 16_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.4 Mobile/15E148 Safari/604.1";
const IPHONE_16_3 = IPHONE_16_4.replace("OS 16_4", "OS 16_3");
const IPAD_17 =
  "Mozilla/5.0 (iPad; CPU OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1";
const ANDROID_10 =
  "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
const ANDROID_9 = ANDROID_10.replace("Android 10", "Android 9");
const DESKTOP =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

describe("cihaz uygunluğu (SFR-002)", () => {
  it("iOS 16.4 ve üstü desteklenir; tarayıcıda açılınca ana ekran rehberi ister", () => {
    expect(detectDevice(IPHONE_16_4, false)).toEqual({
      platform: "ios",
      version: [16, 4],
      supported: true,
      needsInstall: true,
    });
    expect(detectDevice(IPHONE_16_4, true).needsInstall).toBe(false);
    expect(detectDevice(IPAD_17, false).supported).toBe(true);
  });

  it("iOS 16.3 desteklenmez", () => {
    expect(detectDevice(IPHONE_16_3, true).supported).toBe(false);
  });

  it("Android 10 desteklenir, 9 desteklenmez; Android'de kurulum rehberi gerekmez", () => {
    expect(detectDevice(ANDROID_10, false)).toEqual({
      platform: "android",
      version: [10, 0],
      supported: true,
      needsInstall: false,
    });
    expect(detectDevice(ANDROID_9, false).supported).toBe(false);
  });

  it("masaüstü ve tanınmayan cihaz engellenmez", () => {
    expect(detectDevice(DESKTOP, false)).toEqual({
      platform: "other",
      version: null,
      supported: true,
      needsInstall: false,
    });
  });
});
