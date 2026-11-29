-- P9-B8 (0.15): zamanlanmış iş kilidi. Çok örnekli kurulumda aynı iş aynı anda tek örnekte koşar.
-- Kilit süreli kiralamadır: iş bitince locked_until şimdiye çekilir; iş takılır ya da örnek
-- düşerse süre dolunca başka örnek devralır (zaman aşımı). Saat farkı olmasın diye zamanlar
-- veritabanı saatiyle (now()) yazılır.
CREATE TABLE admin.scheduled_job_lock (
    name         VARCHAR(100) PRIMARY KEY,
    locked_by    VARCHAR(200) NOT NULL,   -- örnek + çağrı belirteci; bırakma yalnız sahibince
    locked_at    TIMESTAMPTZ  NOT NULL,
    locked_until TIMESTAMPTZ  NOT NULL
);
