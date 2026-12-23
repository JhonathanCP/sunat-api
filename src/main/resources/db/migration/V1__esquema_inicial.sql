-- Emisores: el servicio admite varios RUC.
CREATE TABLE emisor (
    ruc                    char(11)     PRIMARY KEY,
    razon_social           varchar(1500) NOT NULL,
    nombre_comercial       varchar(1500),
    ubigeo                 char(6)      NOT NULL,
    departamento           varchar(30)  NOT NULL,
    provincia              varchar(30)  NOT NULL,
    distrito               varchar(30)  NOT NULL,
    direccion              varchar(200) NOT NULL,
    codigo_establecimiento char(4)      NOT NULL DEFAULT '0000',
    creado_en              timestamptz  NOT NULL DEFAULT now(),
    actualizado_en         timestamptz  NOT NULL DEFAULT now()
);

-- El régimen que rige es el último cuya fecha ya llegó.
CREATE TABLE emisor_regimen_igv (
    ruc     char(11)    NOT NULL REFERENCES emisor (ruc),
    desde   date        NOT NULL,
    regimen varchar(40) NOT NULL,
    PRIMARY KEY (ruc, desde)
);

-- Tasas de IGV con vigencia. Son datos: cambiar una tasa no necesita una versión nueva.
CREATE TABLE tasa_igv (
    regimen varchar(40)   NOT NULL,
    desde   date          NOT NULL,
    hasta   date,
    igv     numeric(5, 2) NOT NULL CHECK (igv > 0),
    ipm     numeric(5, 2) NOT NULL CHECK (ipm >= 0),
    PRIMARY KEY (regimen, desde),
    CHECK (hasta IS NULL OR hasta >= desde)
);

-- Punto de partida según las leyes 31556, 32219 y 32387. Confirmar con el contador antes de producción.
INSERT INTO tasa_igv (regimen, desde, hasta, igv, ipm) VALUES
    ('GENERAL',                   '2026-01-01', '2026-12-31', 15.50, 2.50),
    ('GENERAL',                   '2027-01-01', NULL,         15.00, 3.00),
    ('MYPE_RESTAURANTES_HOTELES', '2026-01-01', '2026-12-31',  8.00, 2.50),
    ('MYPE_RESTAURANTES_HOTELES', '2027-01-01', '2027-12-31', 12.00, 3.00);

-- Certificado y usuario SOL, cifrados por la aplicación (AES-256-GCM).
CREATE TABLE credencial (
    ruc                char(11)    PRIMARY KEY REFERENCES emisor (ruc),
    certificado        bytea,
    clave_certificado  bytea,
    usuario_sol        varchar(20),
    clave_sol          bytea,
    actualizado_en     timestamptz NOT NULL DEFAULT now()
);

-- Numeración: la fila se bloquea al emitir, así no hay correlativos repetidos ni saltados.
CREATE TABLE serie (
    ruc           char(11) NOT NULL REFERENCES emisor (ruc),
    tipo          char(2)  NOT NULL,
    serie         char(4)  NOT NULL,
    ultimo_numero integer  NOT NULL DEFAULT 0 CHECK (ultimo_numero BETWEEN 0 AND 99999999),
    PRIMARY KEY (ruc, tipo, serie)
);

CREATE TABLE comprobante (
    id                   uuid           PRIMARY KEY,
    ruc                  char(11)       NOT NULL REFERENCES emisor (ruc),
    tipo                 char(2)        NOT NULL,
    serie                char(4)        NOT NULL,
    numero               integer        NOT NULL,
    clave_idempotencia   varchar(100)   NOT NULL,
    huella_solicitud     char(64)       NOT NULL,
    emision              timestamp      NOT NULL,
    moneda               char(3)        NOT NULL,
    adquirente_tipo      varchar(1)     NOT NULL,
    adquirente_numero    varchar(15)    NOT NULL,
    adquirente_nombre    varchar(1500)  NOT NULL,
    tasa_igv             numeric(5, 2)  NOT NULL,
    total_gravado        numeric(14, 2) NOT NULL,
    total_exonerado      numeric(14, 2) NOT NULL,
    total_inafecto       numeric(14, 2) NOT NULL,
    total_igv            numeric(14, 2) NOT NULL,
    total                numeric(14, 2) NOT NULL,
    -- Bytes exactos: ni el XML firmado ni la constancia se reformatean nunca.
    xml_firmado          bytea          NOT NULL,
    hash_firma           varchar(100)   NOT NULL,
    estado               varchar(30)    NOT NULL,
    codigo_sunat         varchar(20),
    descripcion_sunat    text,
    observaciones_sunat  text[]         NOT NULL DEFAULT '{}',
    constancia           bytea,
    intentos             integer        NOT NULL DEFAULT 0,
    proximo_intento      timestamptz    NOT NULL DEFAULT now(),
    creado_en            timestamptz    NOT NULL DEFAULT now(),
    respondido_en        timestamptz,
    UNIQUE (ruc, tipo, serie, numero),
    UNIQUE (ruc, clave_idempotencia)
);

-- Cola de envío: solo indexa lo que falta enviar.
CREATE INDEX comprobante_por_enviar ON comprobante (proximo_intento) WHERE estado = 'PENDIENTE_ENVIO';
