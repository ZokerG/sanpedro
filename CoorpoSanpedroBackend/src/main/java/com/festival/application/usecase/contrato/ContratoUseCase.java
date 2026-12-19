package com.festival.application.usecase.contrato;

import com.festival.application.dto.contrato.*;
import com.festival.entity.EtapaContrato;
import com.festival.entity.TipoDocumentoContrato;
import com.festival.entity.Usuario;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ContratoUseCase {

    // ─── Clientes ───
    List<ClienteDTO> obtenerClientes();
    ClienteDTO crearCliente(ClienteRequestDTO dto);
    ClienteDTO actualizarCliente(Long id, ClienteRequestDTO dto);
    void toggleActivoCliente(Long id);

    // ─── Contratos ───
    ContratosTableroDTO obtenerTablero(EtapaContrato etapa, Long clienteId, String busqueda);
    ContratoDetalleDTO obtenerDetalle(Long id);

    /** Crea el contrato en etapa SOLICITUD con el documento de solicitud del cliente. */
    ContratoDetalleDTO crear(ContratoRequestDTO dto, MultipartFile solicitud, String numero, Usuario usuario);

    /** Crea la solicitud desde un correo: el primer PDF queda como documento de solicitud y el resto como "Otro". */
    ContratoDetalleDTO crearDesdeCorreo(ContratoRequestDTO dto, String gmailId,
                                        java.util.List<com.festival.application.service.contrato.ArchivoAdjunto> adjuntos,
                                        java.time.LocalDate fechaCorreo, Usuario usuario);

    ContratoDetalleDTO actualizar(Long id, ContratoRequestDTO dto, Usuario usuario);

    /**
     * Pasa a la siguiente etapa subiendo el documento que la respalda. Al pasar a ejecución,
     * {@code numero} es el número de la orden de compra (obligatorio) y {@code orden} sus datos.
     * Al pasar a cotización, {@code valor} (subtotal y % de IVA) es obligatorio.
     */
    default ContratoDetalleDTO avanzar(Long id, MultipartFile archivo, String numero, String nota,
                               DatosOrdenCompraDTO orden, com.festival.application.dto.contrato.ValorCotizacionDTO valor, Usuario usuario) {
        return avanzar(id, archivo, numero, nota, orden, valor, null, usuario);
    }

    /** Igual que el anterior; al pasar a Facturado, {@code valor} es el de la factura y {@code facturaVence} su vencimiento. */
    ContratoDetalleDTO avanzar(Long id, MultipartFile archivo, String numero, String nota, DatosOrdenCompraDTO orden,
                               com.festival.application.dto.contrato.ValorCotizacionDTO valor, java.time.LocalDate facturaVence, Usuario usuario);

    /** Documento adicional sin cambiar de etapa (nueva versión de cotización, otra factura, anexos). */
    ContratoDetalleDTO subirDocumento(Long id, TipoDocumentoContrato tipo, MultipartFile archivo, String numero,
                                      String nota, com.festival.application.dto.contrato.ValorCotizacionDTO valor, Usuario usuario);

    ContratoDetalleDTO comentar(Long id, String texto, Usuario usuario);

    ContratoDetalleDTO cancelar(Long id, String motivo, Usuario usuario);
}
