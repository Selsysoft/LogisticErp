/**
 * Test yardımcıları (DA-7.2): süzgeç alanları ZTO tarzı açılır kutudur; değer onay kutuları kutu
 * açılınca çizilir. Testler önce kutuyu açar.
 */
import { fireEvent, screen, waitFor, type waitForOptions } from "@testing-library/react";

const escape = (text: string) => text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");

/** Süzgeç açılır kutuları (alan bölümündeki `aria-haspopup="dialog"` düğmeleri). */
function facetTriggers(): HTMLElement[] {
  return screen
    .queryAllByRole("button")
    .filter((b) => b.getAttribute("aria-haspopup") === "dialog" && b.closest("section"));
}

/** Başlığı verilen süzgeç alanının açılır kutusunu açar (açıksa dokunmaz). */
export function openFacet(title: string) {
  const name = new RegExp(`^${escape(title)}( \\(\\d+\\))? `);
  const trigger = screen.getByRole("button", { name });
  if (trigger.getAttribute("aria-expanded") !== "true") fireEvent.click(trigger);
  return trigger;
}

/** Değer onay kutusunu bulana kadar süzgeç kutularını sırayla açar. */
export function facetOption(name: string | RegExp, options?: waitForOptions) {
  return waitFor(() => {
    const open = screen.queryByRole("checkbox", { name });
    if (open) return open;
    for (const trigger of facetTriggers()) {
      if (trigger.getAttribute("aria-expanded") !== "true") fireEvent.click(trigger);
      const found = screen.queryByRole("checkbox", { name });
      if (found) return found;
    }
    throw new Error(`Süzgeç değeri bulunamadı: ${String(name)}`);
  }, options);
}

/**
 * Adı verilen süzgeç alanı bölgesini (section) bulur ve açılır kutusunu açar; değerler bölgenin
 * içinde çizildiği için `within(bölge)` ile sorgulanabilir.
 */
export function facetRegion(name: string | RegExp) {
  const region = screen.getByRole("region", { name });
  const trigger = region.querySelector<HTMLElement>('button[aria-haspopup="dialog"]');
  if (trigger && trigger.getAttribute("aria-expanded") !== "true") fireEvent.click(trigger);
  return region;
}
