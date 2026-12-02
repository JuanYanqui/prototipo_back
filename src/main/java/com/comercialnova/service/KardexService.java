package com.comercialnova.service;

import com.comercialnova.auth.SesionActiva;
import com.comercialnova.auth.SesionContexto;
import com.comercialnova.dto.MovimientoResponse;
import com.comercialnova.exception.ConflictoEdicionException;
import com.comercialnova.exception.RecursoNoEncontradoException;
import com.comercialnova.exception.StockInsuficienteException;
import com.comercialnova.model.MovimientoInventario;
import com.comercialnova.model.Producto;
import com.comercialnova.model.TipoMovimiento;
import com.comercialnova.repository.MovimientoInventarioRepository;
import com.comercialnova.repository.ProductoRepository;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KardexService {

    private final MovimientoInventarioRepository movimientoRepository;
    private final ProductoRepository productoRepository;

    public KardexService(MovimientoInventarioRepository movimientoRepository,
                         ProductoRepository productoRepository) {
        this.movimientoRepository = movimientoRepository;
        this.productoRepository = productoRepository;
    }

    public void registrar(Producto producto, TipoMovimiento tipo, int cantidad, int stockAnterior,
                          int stockNuevo, String motivo, String responsablePorDefecto) {
        if (cantidad <= 0) {
            return;
        }
        movimientoRepository.save(new MovimientoInventario(producto, tipo, cantidad, stockAnterior,
                stockNuevo, motivo, responsable(responsablePorDefecto)));
    }

    @Transactional
    public MovimientoResponse ingresar(Long productoId, int cantidad, String motivo) {
        return mover(productoId, TipoMovimiento.ENTRADA.name(), cantidad, motivo, null);
    }

    @Transactional
    public MovimientoResponse mover(Long productoId, String tipoTexto, int cantidad, String motivo, Long version) {
        if (cantidad <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor a cero");
        }
        TipoMovimiento tipo = tipoManual(tipoTexto);
        Producto antes = buscar(productoId);
        String nombre = antes.getNombre();
        if (version != null && !version.equals(antes.getVersion())) {
            throw conflicto(nombre, version, antes.getVersion());
        }

        int delta = tipo == TipoMovimiento.ENTRADA ? cantidad : -cantidad;
        int filas = version == null
                ? productoRepository.moverStock(productoId, delta)
                : productoRepository.moverStockConVersion(productoId, delta, version);

        Producto producto = buscar(productoId);
        if (filas == 0) {
            if (version != null && !version.equals(producto.getVersion())) {
                throw conflicto(nombre, version, producto.getVersion());
            }
            throw new StockInsuficienteException(nombre, producto.getStock(), cantidad);
        }

        String detalle = motivo == null || motivo.trim().isEmpty()
                ? (tipo == TipoMovimiento.ENTRADA ? "Ingreso de mercaderia" : "Salida de mercaderia")
                : motivo.trim();
        MovimientoInventario movimiento = movimientoRepository.save(new MovimientoInventario(producto,
                tipo, cantidad, producto.getStock() - delta, producto.getStock(), detalle, responsable(null)));
        return MovimientoResponse.de(movimiento);
    }

    private static TipoMovimiento tipoManual(String tipoTexto) {
        if (tipoTexto == null || tipoTexto.trim().isEmpty()) {
            return TipoMovimiento.ENTRADA;
        }
        String valor = tipoTexto.trim().toUpperCase();
        if (TipoMovimiento.ENTRADA.name().equals(valor)) {
            return TipoMovimiento.ENTRADA;
        }
        if (TipoMovimiento.SALIDA.name().equals(valor)) {
            return TipoMovimiento.SALIDA;
        }
        throw new IllegalArgumentException("El tipo de movimiento debe ser ENTRADA o SALIDA");
    }

    private static ConflictoEdicionException conflicto(String nombre, Long suVersion, Long versionActual) {
        return new ConflictoEdicionException("El producto '" + nombre + "' ya fue modificado por otro usuario"
                + " o por una venta (version que usted abrio: " + suVersion + ", version actual: " + versionActual
                + "). Refresque la lista antes de registrar el movimiento.");
    }

    private Producto buscar(Long productoId) {
        return productoRepository.findById(productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto", productoId));
    }

    @Transactional(readOnly = true)
    public List<MovimientoResponse> movimientos(Long productoId) {
        if (!productoRepository.existsById(productoId)) {
            throw new RecursoNoEncontradoException("Producto", productoId);
        }
        return movimientoRepository.findTop200ByProductoIdOrderByFechaDescIdDesc(productoId).stream()
                .map(MovimientoResponse::de).collect(Collectors.toList());
    }

    private static String responsable(String porDefecto) {
        SesionActiva sesion = SesionContexto.get();
        if (sesion != null) {
            return sesion.getNombre();
        }
        return porDefecto == null || porDefecto.trim().isEmpty() ? "sistema" : porDefecto;
    }
}
