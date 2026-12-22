package com.festival.application.service.nomina;

import com.festival.infrastructure.persistence.repository.AsignacionRepository;

import com.festival.application.dto.nomina.*;
import com.festival.application.service.nomina.calculo.*;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Collator;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Nómina calculada desde la asistencia: crea la del periodo, permite novedades en borrador y la lleva a
 * aprobada (super administrador) y pagada. Los salarios y tarifas se administran aquí (Nómina → Salarios).
 */
@Slf4j
@Service
public class NominaService {

    private static final Collator ES = Collator.getInstance(Locale.forLanguageTag("es"));

    private final NominaRepository nominas;
    private final LiquidacionNominaRepository liquidaciones;
    private final NovedadNominaRepository novedades;
    private final PersonalRepository personal;
    private final AsistenciaRepository asistencias;
    private final ConfigNominaRepository config;
    private final PlantaRepository plantas;
    private final Clock clock;
    private final AsignacionRepository asignaciones;

    public NominaService(NominaRepository nominas, LiquidacionNominaRepository liquidaciones, NovedadNominaRepository novedades,
                         PersonalRepository personal, AsistenciaRepository asistencias, ConfigNominaRepository config,
                         PlantaRepository plantas, Clock clock, AsignacionRepository asignaciones) {
        this.nominas = nominas;
        this.liquidaciones = liquidaciones;
        this.novedades = novedades;
        this.personal = personal;
        this.asistencias = asistencias;
        this.config = config;
        this.plantas = plantas;
        this.clock = clock;
        this.asignaciones = asignaciones;
    }

    // ─── Configuración ───

    @Transactional(readOnly = true)
    public ConfigNominaDTO config() {
        return dto(configActual());
    }

    @Transactional
    public ConfigNominaDTO actualizarConfig(ConfigNominaDTO d, Usuario usuario) {
        exigirSuperAdmin(usuario, "Solo el super administrador cambia la configuración de nómina.");
        ConfigNomina c = configActual();
        if (d.jornadaSemanal() == null || d.jornadaSemanal() < 1 || d.jornadaSemanal() > 60) {
            throw new IllegalArgumentException("La jornada semanal debe estar entre 1 y 60 horas.");
        }
        c.setJornadaSemanal(d.jornadaSemanal());
        c.setSalarioMinimo(positivo(d.salarioMinimo(), "el salario mínimo"));
        c.setAuxilioTransporte(noNegativo(d.auxilioTransporte(), "El auxilio de transporte"));
        c.setRecargoNocturno(porcentaje(d.recargoNocturno()));
        c.setExtraDiurna(porcentaje(d.extraDiurna()));
        c.setExtraNocturna(porcentaje(d.extraNocturna()));
        c.setRecargoDominical(porcentaje(d.recargoDominical()));
        c.setSalud(porcentaje(d.salud()));
        c.setPension(porcentaje(d.pension()));
        if (d.inicioNoche() == null || d.finNoche() == null) throw new IllegalArgumentException("Indica el horario nocturno.");
        c.setInicioNoche(d.inicioNoche());
        c.setFinNoche(d.finNoche());
        config.save(c);
        log.info("Configuración de nómina actualizada por usuario={}", usuario.getId());
        return dto(c);
    }

    // ─── Salarios y tarifas ───

    @Transactional(readOnly = true)
    public List<PagoTrabajadorDTO> trabajadores() {
        return personal.findAll().stream()
                .sorted(Comparator.comparing(Personal::getNombreCompleto, ES))
                .map(NominaService::pago).toList();
    }

    @Transactional
    public PagoTrabajadorDTO actualizarPago(Long personalId, PagoTrabajadorRequestDTO d, Usuario usuario) {
        Personal p = personal.findById(personalId).orElseThrow(() -> new IllegalArgumentException("El trabajador no existe."));
        if (d.formaPago() == null) {
            p.setFormaPagoNomina(null);
            p.setValorPago(null);
            p.setValorHoraExtra(null);
        } else {
            String que = switch (d.formaPago()) {
                case SALARIO -> "el salario mensual";
                case DIA -> "el valor del día";
                case HORA -> "el valor de la hora";
            };
            p.setFormaPagoNomina(d.formaPago());
            p.setValorPago(positivo(d.valorPago(), que));
            p.setValorHoraExtra(d.formaPago() == FormaPagoNomina.SALARIO || d.valorHoraExtra() == null || d.valorHoraExtra().signum() == 0
                    ? null : positivo(d.valorHoraExtra(), "el valor de la hora extra"));
        }
        personal.save(p);
        log.info("Forma de pago del personal={} actualizada por usuario={} ({})", personalId, usuario.getId(), d.formaPago());
        return pago(p);
    }

    // ─── Nóminas ───

    @Transactional(readOnly = true)
    public List<NominaResumenDTO> listar() {
        return nominas.findAll().stream()
                .sorted(Comparator.comparing(Nomina::getDesde).reversed().thenComparing(Nomina::getId, Comparator.reverseOrder()))
                .map(n -> new NominaResumenDTO(n.getId(), n.getDesde(), n.getHasta(), plantaNombre(n), n.getEstado(),
                        n.getLiquidaciones().size(), n.getTotalDevengado(), n.getTotalDeducciones(), n.getTotalNeto(),
                        n.getFechaPago(), n.getCreadaPor(), n.getCreadaEn()))
                .toList();
    }

    @Transactional(readOnly = true)
    public NominaDetalleDTO detalle(Long id) {
        return dto(buscar(id));
    }

    @Transactional
    public NominaDetalleDTO crear(NuevaNominaDTO d, Usuario usuario) {
        if (d.hasta().isBefore(d.desde())) throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial.");
        if (ChronoUnit.DAYS.between(d.desde(), d.hasta()) > 30) throw new IllegalArgumentException("El periodo no puede pasar de 31 días.");
        Planta planta = d.plantaId() == null ? null
                : plantas.findById(d.plantaId()).orElseThrow(() -> new IllegalArgumentException("La planta no existe."));
        nominas.findAll().stream()
                .filter(n -> !n.getDesde().isAfter(d.hasta()) && !n.getHasta().isBefore(d.desde()))
                .filter(n -> n.getPlanta() == null || planta == null || n.getPlanta().getId().equals(planta.getId()))
                .findFirst().ifPresent(n -> {
                    throw new IllegalArgumentException("Ya existe una nómina que cubre esas fechas (" + n.getDesde() + " a "
                            + n.getHasta() + (n.getPlanta() != null ? ", " + n.getPlanta().getNombre() : ", todas las plantas") + ").");
                });
        Nomina n = new Nomina();
        n.setDesde(d.desde());
        n.setHasta(d.hasta());
        n.setPlanta(planta);
        n.setCreadaPor(usuario.getEmail());
        n.setCreadaEn(LocalDateTime.now(clock));
        calcular(n, Map.of(), Map.of());
        Nomina g = nominas.save(n);
        log.info("Nómina {} creada por usuario={}: {} a {}, {} personas, neto {}", g.getId(), usuario.getId(),
                g.getDesde(), g.getHasta(), g.getLiquidaciones().size(), g.getTotalNeto());
        return dto(g);
    }

    /** Vuelve a leer la asistencia y los salarios; conserva las novedades de cada persona. */
    @Transactional
    public NominaDetalleDTO recalcular(Long id, Usuario usuario) {
        Nomina n = enBorrador(id);
        Map<Long, List<NovedadNomina>> previas = new HashMap<>();
        Map<Long, String> justificadas = new HashMap<>();
        for (LiquidacionNomina l : n.getLiquidaciones()) {
            previas.put(l.getPersonal().getId(), new ArrayList<>(l.getNovedades()));
            if (l.getFaltasJustificadas() != null) justificadas.put(l.getPersonal().getId(), l.getFaltasJustificadas());
        }
        n.getLiquidaciones().clear();
        calcular(n, previas, justificadas);
        nominas.save(n);
        log.info("Nómina {} recalculada por usuario={}", id, usuario.getId());
        return dto(n);
    }

    @Transactional
    public NominaDetalleDTO agregarNovedad(Long liquidacionId, NovedadRequestDTO d, Usuario usuario) {
        LiquidacionNomina l = liquidaciones.findById(liquidacionId)
                .orElseThrow(() -> new IllegalArgumentException("La liquidación no existe."));
        Nomina n = enBorrador(l.getNomina().getId());
        String concepto = d.concepto() == null ? "" : d.concepto().strip();
        if (concepto.isEmpty()) throw new IllegalArgumentException("Escribe el concepto de la novedad.");
        NovedadNomina nv = new NovedadNomina();
        nv.setLiquidacion(l);
        nv.setTipo(d.tipo());
        nv.setConcepto(concepto.length() > 150 ? concepto.substring(0, 150) : concepto);
        nv.setValor(positivo(d.valor(), "el valor de la novedad"));
        l.getNovedades().add(nv);
        reliquidar(n, l);
        nominas.save(n);
        log.info("Novedad {} agregada a la liquidación {} por usuario={}", d.tipo(), liquidacionId, usuario.getId());
        return dto(n);
    }

    @Transactional
    public NominaDetalleDTO eliminarNovedad(Long novedadId, Usuario usuario) {
        NovedadNomina nv = novedades.findById(novedadId).orElseThrow(() -> new IllegalArgumentException("La novedad no existe."));
        LiquidacionNomina l = nv.getLiquidacion();
        Nomina n = enBorrador(l.getNomina().getId());
        l.getNovedades().removeIf(x -> x.getId().equals(novedadId));
        reliquidar(n, l);
        nominas.save(n);
        log.info("Novedad {} eliminada por usuario={}", novedadId, usuario.getId());
        return dto(n);
    }

    @Transactional
    public NominaDetalleDTO aprobar(Long id, Usuario usuario) {
        exigirSuperAdmin(usuario, "Solo el super administrador aprueba la nómina.");
        Nomina n = enBorrador(id);
        if (n.getLiquidaciones().isEmpty()) throw new IllegalStateException("La nómina no tiene a nadie para pagar.");
        n.setEstado(EstadoNomina.APROBADA);
        n.setAprobadaPor(usuario.getEmail());
        n.setAprobadaEn(LocalDateTime.now(clock));
        nominas.save(n);
        log.info("Nómina {} aprobada por usuario={}", id, usuario.getId());
        return dto(n);
    }

    /** Devuelve una nómina aprobada a borrador para corregirla. Solo super administrador. */
    @Transactional
    public NominaDetalleDTO devolver(Long id, Usuario usuario) {
        exigirSuperAdmin(usuario, "Solo el super administrador devuelve la nómina a borrador.");
        Nomina n = buscar(id);
        if (n.getEstado() != EstadoNomina.APROBADA) throw new IllegalStateException("Solo una nómina aprobada vuelve a borrador.");
        n.setEstado(EstadoNomina.BORRADOR);
        n.setAprobadaPor(null);
        n.setAprobadaEn(null);
        nominas.save(n);
        log.info("Nómina {} devuelta a borrador por usuario={}", id, usuario.getId());
        return dto(n);
    }

    /** Marca la nómina como pagada: su neto entra al balance como gasto en la fecha de pago. */
    @Transactional
    public NominaDetalleDTO pagar(Long id, LocalDate fechaPago, Usuario usuario) {
        Nomina n = buscar(id);
        if (n.getEstado() != EstadoNomina.APROBADA) throw new IllegalStateException("La nómina debe estar aprobada para marcarla como pagada.");
        if (fechaPago == null) throw new IllegalArgumentException("Indica la fecha de pago.");
        if (fechaPago.isAfter(LocalDate.now(clock))) throw new IllegalArgumentException("La fecha de pago no puede ser futura.");
        n.setEstado(EstadoNomina.PAGADA);
        n.setFechaPago(fechaPago);
        n.setPagadaPor(usuario.getEmail());
        nominas.save(n);
        log.info("Nómina {} pagada ({}) por usuario={}, neto {}", id, fechaPago, usuario.getId(), n.getTotalNeto());
        return dto(n);
    }

    @Transactional
    public void eliminar(Long id, Usuario usuario) {
        Nomina n = buscar(id);
        if (n.getEstado() != EstadoNomina.BORRADOR) throw new IllegalStateException("Solo se puede eliminar una nómina en borrador.");
        nominas.delete(n);
        log.info("Nómina {} eliminada por usuario={}", id, usuario.getId());
    }

    /** Para el desprendible y el envío por correo. */
    @Transactional(readOnly = true)
    public LiquidacionNomina liquidacion(Long id) {
        LiquidacionNomina l = liquidaciones.findById(id).orElseThrow(() -> new IllegalArgumentException("La liquidación no existe."));
        l.getNovedades().size();
        l.getPersonal().getNombreCompleto();
        if (l.getPersonal().getCargo() != null) l.getPersonal().getCargo().getNombre();
        if (l.getNomina().getPlanta() != null) l.getNomina().getPlanta().getNombre();
        return l;
    }

    @Transactional
    public void marcarEnviado(Long liquidacionId) {
        liquidaciones.findById(liquidacionId).ifPresent(l -> {
            l.setEnviadoEn(LocalDateTime.now(clock));
            liquidaciones.save(l);
        });
    }

    // ─── Cálculo ───

    private void calcular(Nomina n, Map<Long, List<NovedadNomina>> previas, Map<Long, String> justificadas) {
        ParametrosNomina p = parametros();
        Map<Long, List<Asistencia>> porPersona = jornadas(n.getDesde(), n.getHasta());
        List<String> omitidos = new ArrayList<>();
        List<Personal> candidatos = personal.findAll().stream()
                .filter(x -> n.getPlanta() == null || (x.getPlanta() != null && x.getPlanta().getId().equals(n.getPlanta().getId())))
                .filter(x -> x.getUsuario() == null || x.getUsuario().isActivo())
                .sorted(Comparator.comparing(Personal::getNombreCompleto, ES))
                .toList();
        for (Personal x : candidatos) {
            List<Asistencia> suyas = porPersona.getOrDefault(x.getId(), List.of());
            if (x.getFormaPagoNomina() == null || x.getValorPago() == null) {
                omitidos.add(x.getNombreCompleto());
                continue;
            }
            // Sin ninguna jornada válida en el periodo no trabajó (o aún no empieza): no se liquida, sea cual sea la forma de pago
            if (suyas.stream().noneMatch(a -> jornadaValida(a, p))) continue;
            LiquidacionNomina l = new LiquidacionNomina();
            l.setNomina(n);
            l.setPersonal(x);
            l.setFormaPago(x.getFormaPagoNomina());
            l.setValorPago(x.getValorPago());
            l.setValorHoraExtra(x.getValorHoraExtra());
            l.setFaltasJustificadas(justificadas.get(x.getId()));
            for (NovedadNomina v : previas.getOrDefault(x.getId(), List.of())) {
                NovedadNomina c = new NovedadNomina();
                c.setLiquidacion(l);
                c.setTipo(v.getTipo());
                c.setConcepto(v.getConcepto());
                c.setValor(v.getValor());
                l.getNovedades().add(c);
            }
            aplicar(l, suyas, n, p);
            n.getLiquidaciones().add(l);
        }
        n.setOmitidos(omitidos.isEmpty() ? null : String.join("|", omitidos));
        totalizar(n);
    }

    private void reliquidar(Nomina n, LiquidacionNomina l) {
        List<Asistencia> suyas = jornadas(n.getDesde(), n.getHasta()).getOrDefault(l.getPersonal().getId(), List.of());
        aplicar(l, suyas, n, parametros());
        totalizar(n);
    }

    private void aplicar(LiquidacionNomina l, List<Asistencia> suyas, Nomina n, ParametrosNomina p) {
        BigDecimal bonif = suma(l, NovedadNomina.Tipo.BONIFICACION), desc = suma(l, NovedadNomina.Tipo.DESCUENTO);
        int diasPeriodo = CalculadoraNomina.diasPeriodo(n.getDesde(), n.getHasta());
        // Quien empezó a trabajar dentro del periodo se cuenta desde su primera jornada: antes ni falta ni se paga
        LocalDate primera = asistencias.primeraJornada(l.getPersonal().getId());
        LocalDate inicio = primera != null && primera.isAfter(n.getDesde()) && !primera.isAfter(n.getHasta()) ? primera : null;
        if (inicio != null) diasPeriodo = Math.max(0, diasPeriodo - (int) ChronoUnit.DAYS.between(n.getDesde(), inicio));
        Map<Asistencia, Integer> extraSinTurno = extrasSinTurno(suyas, p);
        List<DiaTrabajado> dias = suyas.stream()
                .map(a -> new DiaTrabajado(a.getFecha(), a.getHoraEntrada(), a.getHoraSalida(), a.getInicioDescanso(),
                        a.getMinutosDescanso(), extraSinTurno.getOrDefault(a, a.getMinutosExtra())))
                .sorted(Comparator.comparing(DiaTrabajado::entrada))
                .toList();
        Set<LocalDate> conJornada = dias.stream()
                .filter(d -> CalculadoraNomina.clasificar(d, p).total() >= CalculadoraNomina.MINUTOS_MINIMOS_JORNADA)
                .map(DiaTrabajado::fecha).collect(Collectors.toSet());
        Turno turno = l.getPersonal().getTurno();
        boolean sinTurno = turno == null || turno.getDiasLaborales() == null || turno.getDiasLaborales().isEmpty();
        // Los días programados (asignación a una planta) también se debían trabajar, aunque no sean laborales de su turno
        Set<LocalDate> asignadas = asignaciones.findByPersonalIdAndFechaBetween(l.getPersonal().getId(), n.getDesde(), n.getHasta())
                .stream().filter(x -> !x.isQuitada()).map(x -> x.getFecha()).collect(Collectors.toSet());
        List<LocalDate> faltas = faltas(sinTurno ? LUNES_A_SABADO : turno.getDiasLaborales(), asignadas,
                inicio != null ? inicio : n.getDesde(), n, conJornada);
        Set<LocalDate> justificadas = fechas(l.getFaltasJustificadas()).stream().filter(faltas::contains)
                .collect(Collectors.toCollection(TreeSet::new));
        l.setFaltasJustificadas(texto(justificadas));
        int sinJustificar = faltas.size() - justificadas.size();

        ResultadoLiquidacion r = CalculadoraNomina.liquidar(new EntradaLiquidacion(l.getFormaPago(), l.getValorPago(),
                l.getValorHoraExtra(), diasPeriodo, dias, bonif, desc, sinJustificar), p);
        Minutos m = r.minutos();
        l.setValorHora(r.valorHora());
        l.setDiasPeriodo(diasPeriodo);
        l.setDiasTrabajados(r.diasTrabajados());
        l.setDiasPagados(r.diasPagados());
        l.setAusencias(faltas.size());
        l.setFaltas(texto(faltas));
        l.setSinTurno(sinTurno);
        l.setInicioLabores(inicio);
        l.setRegistrosCortos(texto(new TreeSet<>(r.registrosCortos())));
        l.setMinOrdDiu(m.ordDiu()); l.setMinOrdNoc(m.ordNoc()); l.setMinOrdDomDiu(m.ordDomDiu()); l.setMinOrdDomNoc(m.ordDomNoc());
        l.setMinExtDiu(m.extDiu()); l.setMinExtNoc(m.extNoc()); l.setMinExtDomDiu(m.extDomDiu()); l.setMinExtDomNoc(m.extDomNoc());
        l.setBasico(r.basico()); l.setRecargos(r.recargos()); l.setExtras(r.extras()); l.setAuxilio(r.auxilio());
        l.setBonificaciones(r.bonificaciones()); l.setDescuentos(r.descuentos()); l.setSalud(r.salud()); l.setPension(r.pension());
        l.setDevengado(r.devengado()); l.setDeducciones(r.deducciones()); l.setNeto(r.neto());
        l.setDetalleDias(r.detalle().stream().map(NominaService::linea).collect(Collectors.joining("\n")));
    }

    /**
     * Sin turno programado no hay con qué comparar: lo que pase de la jornada diaria (semanal / 6) en el DÍA es extra,
     * sumando todas sus jornadas (p. ej. mañana y tarde marcando al almuerzo). Las extras son las últimas horas del día:
     * se asignan desde la última jornada hacia atrás. Las jornadas de menos de 15 minutos no cuentan.
     */
    static Map<Asistencia, Integer> extrasSinTurno(List<Asistencia> suyas, ParametrosNomina p) {
        int jornadaDiaria = p.jornadaSemanal() * 60 / 6;
        Map<Asistencia, Integer> extra = new IdentityHashMap<>();
        Map<LocalDate, List<Asistencia>> porDia = suyas.stream()
                .filter(a -> a.getInicioProgramado() == null || a.getFinProgramado() == null)
                .collect(Collectors.groupingBy(Asistencia::getFecha));
        porDia.values().forEach(delDia -> {
            List<Asistencia> validas = delDia.stream().filter(a -> jornadaValida(a, p))
                    .sorted(Comparator.comparing(Asistencia::getHoraEntrada)).toList();
            delDia.forEach(a -> extra.put(a, 0));
            int restante = Math.max(0, validas.stream().mapToInt(Asistencia::getMinutosTrabajados).sum() - jornadaDiaria);
            for (int i = validas.size() - 1; i >= 0 && restante > 0; i--) {
                int aqui = Math.min(restante, validas.get(i).getMinutosTrabajados());
                extra.put(validas.get(i), aqui);
                restante -= aqui;
            }
        });
        return extra;
    }

    private static boolean jornadaValida(Asistencia a, ParametrosNomina p) {
        return CalculadoraNomina.clasificar(new DiaTrabajado(a.getFecha(), a.getHoraEntrada(), a.getHoraSalida(),
                a.getInicioDescanso(), a.getMinutosDescanso(), 0), p).total() >= CalculadoraNomina.MINUTOS_MINIMOS_JORNADA;
    }

    private static final Set<DayOfWeek> LUNES_A_SABADO = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY);

    /** Días laborales (del turno, o lunes a sábado sin turno; los domingos son descanso) sin festivos, más los días asignados, desde el inicio y hasta hoy, sin jornada válida. */
    private List<LocalDate> faltas(Set<DayOfWeek> laborales, Set<LocalDate> asignadas, LocalDate desde, Nomina n,
                                   Set<LocalDate> conJornada) {
        LocalDate fin = n.getHasta().isAfter(LocalDate.now(clock)) ? LocalDate.now(clock) : n.getHasta();
        List<LocalDate> l = new ArrayList<>();
        for (LocalDate d = desde; !d.isAfter(fin); d = d.plusDays(1)) {
            boolean debia = asignadas.contains(d) || (laborales.contains(d.getDayOfWeek()) && !FestivosColombia.esFestivo(d));
            if (debia && !conJornada.contains(d)) l.add(d);
        }
        return l;
    }

    /** Marca qué faltas están justificadas (incapacidad, permiso, vacaciones…): esas se pagan. */
    @Transactional
    public NominaDetalleDTO justificarFaltas(Long liquidacionId, List<LocalDate> justificadas, Usuario usuario) {
        LiquidacionNomina l = liquidaciones.findById(liquidacionId)
                .orElseThrow(() -> new IllegalArgumentException("La liquidación no existe."));
        Nomina n = enBorrador(l.getNomina().getId());
        Set<LocalDate> faltas = new HashSet<>(fechas(l.getFaltas()));
        Set<LocalDate> elegidas = new TreeSet<>(justificadas == null ? List.of() : justificadas);
        if (!faltas.containsAll(elegidas)) throw new IllegalArgumentException("Solo se pueden justificar días marcados como falta.");
        l.setFaltasJustificadas(texto(elegidas));
        reliquidar(n, l);
        nominas.save(n);
        log.info("Faltas justificadas de la liquidación {} actualizadas por usuario={}: {} de {}", liquidacionId, usuario.getId(),
                elegidas.size(), faltas.size());
        return dto(n);
    }

    private static List<LocalDate> fechas(String texto) {
        if (texto == null || texto.isBlank()) return List.of();
        return Arrays.stream(texto.split(",")).map(String::strip).filter(x -> !x.isEmpty()).map(LocalDate::parse).toList();
    }

    private static String texto(Collection<LocalDate> fechas) {
        return fechas.isEmpty() ? null : fechas.stream().map(LocalDate::toString).collect(Collectors.joining(","));
    }

    private Map<Long, List<Asistencia>> jornadas(LocalDate desde, LocalDate hasta) {
        return asistencias.findByFechaBetween(desde, hasta).stream()
                .filter(a -> a.getPersonal() != null && a.getHoraEntrada() != null && a.getHoraSalida() != null)
                .collect(Collectors.groupingBy(a -> a.getPersonal().getId()));
    }

    private static void totalizar(Nomina n) {
        n.setTotalDevengado(n.getLiquidaciones().stream().map(LiquidacionNomina::getDevengado).reduce(BigDecimal.ZERO, BigDecimal::add));
        n.setTotalDeducciones(n.getLiquidaciones().stream().map(LiquidacionNomina::getDeducciones).reduce(BigDecimal.ZERO, BigDecimal::add));
        n.setTotalNeto(n.getLiquidaciones().stream().map(LiquidacionNomina::getNeto).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal suma(LiquidacionNomina l, NovedadNomina.Tipo tipo) {
        return l.getNovedades().stream().filter(v -> v.getTipo() == tipo).map(NovedadNomina::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private ParametrosNomina parametros() {
        ConfigNomina c = configActual();
        return new ParametrosNomina(c.getJornadaSemanal(), c.getSalarioMinimo(), c.getAuxilioTransporte(), c.getRecargoNocturno(),
                c.getExtraDiurna(), c.getExtraNocturna(), c.getRecargoDominical(), c.getSalud(), c.getPension(),
                c.getInicioNoche(), c.getFinNoche());
    }

    private ConfigNomina configActual() {
        return config.findById(ConfigNomina.ID).orElseGet(ConfigNomina::new);
    }

    // ─── Detalle por día (texto compacto) ───

    static String linea(DetalleDia d) {
        Minutos m = d.minutos();
        return d.fecha() + "|" + d.entrada() + "|" + d.salida() + "|" + m.ordDiu() + "," + m.ordNoc() + "," + m.ordDomDiu() + ","
                + m.ordDomNoc() + "," + m.extDiu() + "," + m.extNoc() + "," + m.extDomDiu() + "," + m.extDomNoc();
    }

    public static List<LiquidacionDTO.Dia> dias(String texto) {
        if (texto == null || texto.isBlank()) return List.of();
        List<LiquidacionDTO.Dia> l = new ArrayList<>();
        for (String fila : texto.split("\n")) {
            String[] c = fila.split("\\|");
            int[] v = Arrays.stream(c[3].split(",")).mapToInt(Integer::parseInt).toArray();
            l.add(new LiquidacionDTO.Dia(LocalDate.parse(c[0]), LocalDateTime.parse(c[1]), LocalDateTime.parse(c[2]),
                    new Minutos(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7])));
        }
        return l;
    }

    // ─── Mapeo y apoyo ───

    public static LiquidacionDTO dto(LiquidacionNomina l) {
        Personal x = l.getPersonal();
        return new LiquidacionDTO(l.getId(), x.getId(), x.getNombreCompleto(), x.getNumeroDocumento(),
                x.getCargo() != null ? x.getCargo().getNombre() : null, x.getEmail(), l.getFormaPago(), l.getValorPago(),
                l.getValorHoraExtra(), l.getValorHora(), l.getDiasPeriodo(), l.getDiasTrabajados(), l.getAusencias(),
                new Minutos(l.getMinOrdDiu(), l.getMinOrdNoc(), l.getMinOrdDomDiu(), l.getMinOrdDomNoc(),
                        l.getMinExtDiu(), l.getMinExtNoc(), l.getMinExtDomDiu(), l.getMinExtDomNoc()),
                l.getBasico(), l.getRecargos(), l.getExtras(), l.getAuxilio(), l.getBonificaciones(), l.getDescuentos(),
                l.getSalud(), l.getPension(), l.getDevengado(), l.getDeducciones(), l.getNeto(),
                l.getNovedades().stream().map(v -> new LiquidacionDTO.Novedad(v.getId(), v.getTipo(), v.getConcepto(), v.getValor())).toList(),
                dias(l.getDetalleDias()), l.getEnviadoEn(),
                l.getDiasPagados() != null ? l.getDiasPagados() : l.getDiasTrabajados(), Boolean.TRUE.equals(l.getSinTurno()),
                faltasDto(l), fechas(l.getRegistrosCortos()), l.getInicioLabores());
    }

    private static List<LiquidacionDTO.Falta> faltasDto(LiquidacionNomina l) {
        Set<LocalDate> j = new HashSet<>(fechas(l.getFaltasJustificadas()));
        return fechas(l.getFaltas()).stream().map(f -> new LiquidacionDTO.Falta(f, j.contains(f))).toList();
    }

    private NominaDetalleDTO dto(Nomina n) {
        return new NominaDetalleDTO(n.getId(), n.getDesde(), n.getHasta(), n.getPlanta() != null ? n.getPlanta().getId() : null,
                plantaNombre(n), n.getEstado(), n.getTotalDevengado(), n.getTotalDeducciones(), n.getTotalNeto(),
                n.getCreadaPor(), n.getCreadaEn(), n.getAprobadaPor(), n.getAprobadaEn(), n.getFechaPago(), n.getPagadaPor(),
                n.getOmitidos() == null ? List.of() : List.of(n.getOmitidos().split("\\|")),
                n.getLiquidaciones().stream().map(NominaService::dto).toList());
    }

    private static String plantaNombre(Nomina n) {
        return n.getPlanta() != null ? n.getPlanta().getNombre() : "Todas las plantas";
    }

    private static ConfigNominaDTO dto(ConfigNomina c) {
        return new ConfigNominaDTO(c.getJornadaSemanal(), c.getSalarioMinimo(), c.getAuxilioTransporte(), c.getRecargoNocturno(),
                c.getExtraDiurna(), c.getExtraNocturna(), c.getRecargoDominical(), c.getSalud(), c.getPension(),
                c.getInicioNoche(), c.getFinNoche());
    }

    private static PagoTrabajadorDTO pago(Personal p) {
        return new PagoTrabajadorDTO(p.getId(), p.getNombreCompleto(), p.getNumeroDocumento(),
                p.getCargo() != null ? p.getCargo().getNombre() : null, p.getPlanta() != null ? p.getPlanta().getNombre() : null,
                p.getTipoPersonal() != null ? p.getTipoPersonal().getNombre() : null,
                p.getFormaPagoNomina(), p.getValorPago(), p.getValorHoraExtra());
    }

    private Nomina buscar(Long id) {
        return nominas.findById(id).orElseThrow(() -> new IllegalArgumentException("La nómina no existe."));
    }

    private Nomina enBorrador(Long id) {
        Nomina n = buscar(id);
        if (n.getEstado() != EstadoNomina.BORRADOR) throw new IllegalStateException("Solo se puede cambiar una nómina en borrador.");
        return n;
    }

    private static void exigirSuperAdmin(Usuario u, String mensaje) {
        if (!u.esSuperAdmin()) throw new AccessDeniedException(mensaje);
    }

    private static BigDecimal positivo(BigDecimal v, String que) {
        if (v == null || v.setScale(0, RoundingMode.HALF_UP).signum() <= 0) throw new IllegalArgumentException("Indica " + que + ".");
        return v.setScale(0, RoundingMode.HALF_UP);
    }

    private static BigDecimal noNegativo(BigDecimal v, String que) {
        if (v == null || v.signum() < 0) throw new IllegalArgumentException(que + " no puede ser negativo.");
        return v.setScale(0, RoundingMode.HALF_UP);
    }

    private static BigDecimal porcentaje(BigDecimal v) {
        if (v == null || v.signum() < 0 || v.compareTo(new BigDecimal("300")) > 0) {
            throw new IllegalArgumentException("Los porcentajes deben estar entre 0 y 300.");
        }
        return v;
    }
}
