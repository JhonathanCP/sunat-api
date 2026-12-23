package com.qt.application;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.ComprobanteRegistrado;
import com.qt.application.puerto.ComprobanteRepository;
import com.qt.application.puerto.CredencialRepository;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.EmisorRepository;
import com.qt.application.puerto.EnvioPendiente;
import com.qt.application.puerto.SerieRepository;
import com.qt.application.puerto.TasaIgvRepository;
import com.qt.application.puerto.XmlFirmado;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.RegimenAsignado;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.TablaTasasIgv;
import com.qt.domain.igv.VigenciaTasa;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Dobles en memoria de los puertos de persistencia, para probar los casos de uso sin base de datos. */
final class RepositoriosEnMemoria {

    final Map<Ruc, Emisor> emisores = new HashMap<>();
    final List<VigenciaTasa> tasas = new ArrayList<>();
    final Map<String, SerieRegistrada> series = new HashMap<>();
    final Map<Ruc, CertificadoDigital> certificados = new HashMap<>();
    final Map<Ruc, CredencialSol> usuariosSol = new HashMap<>();
    final Map<UUID, Fila> comprobantes = new LinkedHashMap<>();

    /** Estado mutable de un comprobante guardado. */
    static final class Fila {
        Comprobante comprobante;
        XmlFirmado xml;
        String clave;
        String huella;
        EstadoComprobante estado = EstadoComprobante.PENDIENTE_ENVIO;
        RespuestaSunat respuesta;
        String motivo;
        int intentos;
        Instant proximoIntento = Instant.EPOCH;
    }

    EmisorRepository emisores() {
        return new EmisorRepository() {
            @Override
            public void guardar(Emisor emisor) {
                emisores.put(emisor.ruc(), emisor);
            }

            @Override
            public void asignarRegimen(Ruc ruc, RegimenAsignado regimen) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<Emisor> buscar(Ruc ruc) {
                return Optional.ofNullable(emisores.get(ruc));
            }

            @Override
            public List<Emisor> listar() {
                return List.copyOf(emisores.values());
            }
        };
    }

    TasaIgvRepository tasas() {
        return new TasaIgvRepository() {
            @Override
            public TablaTasasIgv cargar() {
                return new TablaTasasIgv(tasas);
            }

            @Override
            public void guardar(VigenciaTasa vigencia) {
                tasas.removeIf(vigencia::esLaMismaQue);
                tasas.add(vigencia);
            }
        };
    }

    SerieRepository series() {
        return new SerieRepository() {
            @Override
            public boolean crear(SerieRegistrada serie) {
                return series.putIfAbsent(clave(serie.ruc(), serie.tipo(), serie.serie()), serie) == null;
            }

            @Override
            public List<SerieRegistrada> listar(Ruc ruc) {
                return series.values().stream().filter(serie -> serie.ruc().equals(ruc)).toList();
            }

            @Override
            public Optional<SerieRegistrada> bloquear(Ruc ruc, TipoComprobante tipo, String serie) {
                return Optional.ofNullable(series.get(clave(ruc, tipo, serie)));
            }

            @Override
            public void consumir(Ruc ruc, NumeroComprobante numero) {
                series.put(clave(ruc, numero.tipo(), numero.serie()),
                        new SerieRegistrada(ruc, numero.tipo(), numero.serie(), numero.correlativo()));
            }
        };
    }

    CredencialRepository credenciales() {
        return new CredencialRepository() {
            @Override
            public void guardarCertificado(Ruc ruc, byte[] pkcs12, String clave) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void guardarSol(Ruc ruc, CredencialSol credencial) {
                usuariosSol.put(ruc, credencial);
            }

            @Override
            public Optional<CertificadoDigital> certificado(Ruc ruc) {
                return Optional.ofNullable(certificados.get(ruc));
            }

            @Override
            public Optional<CredencialSol> sol(Ruc ruc) {
                return Optional.ofNullable(usuariosSol.get(ruc));
            }
        };
    }

    ComprobanteRepository comprobantes() {
        return new ComprobanteRepository() {
            @Override
            public void registrar(Comprobante comprobante, XmlFirmado xml, String claveIdempotencia, String huellaSolicitud) {
                Fila fila = new Fila();
                fila.comprobante = comprobante;
                fila.xml = xml;
                fila.clave = claveIdempotencia;
                fila.huella = huellaSolicitud;
                comprobantes.put(comprobante.id(), fila);
            }

            @Override
            public Optional<ComprobanteRegistrado> buscar(UUID id) {
                return Optional.ofNullable(comprobantes.get(id)).map(RepositoriosEnMemoria::registrado);
            }

            @Override
            public Optional<ComprobanteRegistrado> buscarPorClave(Ruc ruc, String claveIdempotencia) {
                return comprobantes.values().stream()
                        .filter(fila -> fila.comprobante.ruc().equals(ruc) && fila.clave.equals(claveIdempotencia))
                        .findFirst()
                        .map(RepositoriosEnMemoria::registrado);
            }

            @Override
            public Optional<byte[]> xmlFirmado(UUID id) {
                return Optional.ofNullable(comprobantes.get(id)).map(fila -> fila.xml.contenido());
            }

            @Override
            public Optional<byte[]> constancia(UUID id) {
                return Optional.ofNullable(comprobantes.get(id)).map(fila -> fila.respuesta).map(RespuestaSunat::constancia);
            }

            @Override
            public Optional<EnvioPendiente> tomarPendiente(Instant ahora, Duration reserva) {
                Optional<Fila> tomada = comprobantes.values().stream()
                        .filter(fila -> fila.estado == EstadoComprobante.PENDIENTE_ENVIO && !fila.proximoIntento.isAfter(ahora))
                        .findFirst();
                tomada.ifPresent(fila -> {
                    fila.intentos++;
                    fila.proximoIntento = ahora.plus(reserva);
                });
                return tomada.map(fila -> new EnvioPendiente(fila.comprobante.id(), fila.comprobante.ruc(),
                        fila.comprobante.numero(), fila.xml.contenido(), fila.intentos));
            }

            @Override
            public void registrarRespuesta(UUID id, EstadoComprobante estado, RespuestaSunat respuesta, Instant momento) {
                comprobantes.get(id).estado = estado;
                comprobantes.get(id).respuesta = respuesta;
            }

            @Override
            public void reprogramar(UUID id, Instant proximoIntento, String motivo) {
                comprobantes.get(id).proximoIntento = proximoIntento;
                comprobantes.get(id).motivo = motivo;
            }

            @Override
            public boolean reabrir(UUID id, Instant ahora) {
                throw new UnsupportedOperationException();
            }
        };
    }

    private static String clave(Ruc ruc, TipoComprobante tipo, String serie) {
        return ruc + "-" + tipo.codigo() + "-" + serie;
    }

    private static ComprobanteRegistrado registrado(Fila fila) {
        Comprobante comprobante = fila.comprobante;
        return new ComprobanteRegistrado(comprobante.id(), comprobante.ruc(), comprobante.numero(), comprobante.emision(),
                comprobante.moneda(), comprobante.adquirente(), comprobante.tasa().total(), comprobante.totales(), fila.xml.hash(),
                fila.huella, fila.estado, null, null, List.of(), fila.intentos);
    }
}
