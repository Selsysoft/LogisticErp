-- Z-P9-B6 · kullanıcıya kullanıcı kodu ve cep telefonu (3.8). Kod büyük harfle saklanır; etkin
-- kayıtlar arasında tekildir, boş kod çakışmaz.
ALTER TABLE app_user
    ADD COLUMN user_code    VARCHAR(30),
    ADD COLUMN mobile_phone VARCHAR(30);

CREATE UNIQUE INDEX app_user_code_active_uq ON app_user (user_code)
    WHERE deleted = FALSE AND user_code IS NOT NULL;
