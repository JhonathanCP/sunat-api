package com.qt.application;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.CredencialRepository;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.EmisorRepository;
import com.qt.application.puerto.LectorCertificado;
import com.qt.application.puerto.SerieRepository;
import com.qt.domain.ReglaNegocioException;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.RegimenAsignado;
import com.qt.domain.emisor.Ruc;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/** Alta y configuración de los RUC que emiten con el servicio. */
@ApplicationScoped
public class AdministrarEmisores {

    private final EmisorRepository emisores;
    private final SerieRepository series;
    private final CredencialRepository credenciales;
    private final LectorCertificado lector;
    private final Clock reloj;

    public AdministrarEmisores(EmisorRepository emisores, SerieRepository series, CredencialRepository credenciales,
            LectorCertificado lector, Clock reloj) {
        this.emisores = emisores;
        this.series = series;
        this.credenciales = credenciales;
        this.lector = lector;
        this.reloj = reloj;
    }

    /** Crea o actualiza los datos del emisor. Los regímenes incluidos se asignan; los anteriores se conservan. */
    @Transactional
    public Emisor guardar(Emisor emisor) {
        emisores.guardar(emisor);
        emisor.regimenes().forEach(regimen -> emisores.asignarRegimen(emisor.ruc(), regimen));
        return exigir(emisor.ruc());
    }

    public Optional<Emisor> buscar(Ruc ruc) {
        return emisores.buscar(ruc);
    }

    public List<Emisor> listar() {
        return emisores.listar();
    }

    @Transactional
    public void asignarRegimen(Ruc ruc, RegimenAsignado regimen) {
        exigir(ruc);
        emisores.asignarRegimen(ruc, regimen);
    }

    @Transactional
    public void crearSerie(SerieRegistrada serie) {
        exigir(serie.ruc());
        if (!series.crear(serie)) {
            throw new ReglaNegocioException("SERIE_DUPLICADA", "La serie " + serie.serie() + " ya existe para el RUC " + serie.ruc());
        }
    }

    public List<SerieRegistrada> series(Ruc ruc) {
        return series.listar(ruc);
    }

    /** Guarda el certificado solo si abre con esa clave y está vigente. */
    @Transactional
    public CertificadoDigital guardarCertificado(Ruc ruc, byte[] pkcs12, String clave) {
        exigir(ruc);
        CertificadoDigital certificado = lector.abrir(pkcs12, clave);
        if (!certificado.vigenteEn(reloj.instant())) {
            throw new ReglaNegocioException("CERTIFICADO_VENCIDO", "El certificado no está vigente. Vence: " + certificado.vence());
        }
        credenciales.guardarCertificado(ruc, pkcs12, clave);
        return certificado;
    }

    @Transactional
    public void guardarSol(Ruc ruc, CredencialSol credencial) {
        exigir(ruc);
        credenciales.guardarSol(ruc, credencial);
    }

    private Emisor exigir(Ruc ruc) {
        return emisores.buscar(ruc)
                .orElseThrow(() -> new ReglaNegocioException("EMISOR_NO_REGISTRADO", "El RUC " + ruc + " no está registrado"));
    }
}
