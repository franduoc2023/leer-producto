package com.funciones.leerproducto;

import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.*;
import java.util.*;


public class LeerProductoFunctions {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static class ProductoOut {
        public Long id;
        public String nombre;
        public String sku;
        public Double precio;
        public String activo;
        ProductoOut(Long id, String nombre, String sku, Double precio, String activo) {
            this.id = id; this.nombre = nombre; this.sku = sku; this.precio = precio; this.activo = activo;
        }
    }

    @FunctionName("listarProductos")
    public HttpResponseMessage listar(
            @HttpTrigger(
                    name = "req",
                    methods = {HttpMethod.GET},
                    authLevel = AuthorizationLevel.ANONYMOUS,
                    route = "productos/leer"
            ) HttpRequestMessage<Optional<String>> request,
            final ExecutionContext context) {

        try (Connection conn = openConn()) {
            String sql = "SELECT ID, NOMBRE, SKU, PRECIO, ACTIVO FROM PRODUCTO ORDER BY ID";
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                List<ProductoOut> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(new ProductoOut(
                            rs.getLong("ID"),
                            rs.getString("NOMBRE"),
                            rs.getString("SKU"),
                            rs.getDouble("PRECIO"),
                            rs.getString("ACTIVO")
                    ));
                }
                return json(request, HttpStatus.OK, list);
            }
        } catch (Exception e) {
            return error(request, e);
        }
    }

    @FunctionName("leerProducto")
    public HttpResponseMessage leerPorId(
            @HttpTrigger(
                    name = "req",
                    methods = {HttpMethod.GET},
                    authLevel = AuthorizationLevel.ANONYMOUS,
                    route = "productos/leer/{id}"   // SIN '?'
            ) HttpRequestMessage<Optional<String>> request,
            @BindingName("id") String id,
            final ExecutionContext context) {

        try {
            long pid = Long.parseLong(id);

            try (Connection conn = openConn()) {
                String sql = "SELECT ID, NOMBRE, SKU, PRECIO, ACTIVO FROM PRODUCTO WHERE ID = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setLong(1, pid);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            return request.createResponseBuilder(HttpStatus.NOT_FOUND)
                                    .header("Content-Type", "application/json")
                                    .body("{\"error\":\"Producto no encontrado\"}")
                                    .build();
                        }
                        ProductoOut p = new ProductoOut(
                                rs.getLong("ID"),
                                rs.getString("NOMBRE"),
                                rs.getString("SKU"),
                                rs.getDouble("PRECIO"),
                                rs.getString("ACTIVO")
                        );
                        return json(request, HttpStatus.OK, p);
                    }
                }
            }
        } catch (NumberFormatException nfe) {
            return bad(request, "id debe ser numérico");
        } catch (Exception e) {
            return error(request, e);
        }
    }


    private static Connection openConn() throws Exception {

        String tnsAdmin = System.getenv("TNS_ADMIN");
        if (tnsAdmin != null && !tnsAdmin.isBlank()) {
            System.setProperty("oracle.net.tns_admin", tnsAdmin);
        }
        String url  = getenvOrThrow("DB_URL");
        String user = getenvOrThrow("DB_USER");
        String pass = getenvOrThrow("DB_PASS");
        return DriverManager.getConnection(url, user, pass);
    }

    private static <T> HttpResponseMessage json(HttpRequestMessage<?> req, HttpStatus status, T obj) throws Exception {
        return req.createResponseBuilder(status)
                .header("Content-Type", "application/json")
                .body(MAPPER.writeValueAsString(obj))
                .build();
    }

    private static HttpResponseMessage bad(HttpRequestMessage<?> req, String msg) {
        return req.createResponseBuilder(HttpStatus.BAD_REQUEST)
                .header("Content-Type", "application/json")
                .body("{\"error\":\"" + escape(msg) + "\"}")
                .build();
    }

    private static HttpResponseMessage error(HttpRequestMessage<?> req, Exception e) {
        String msg = e.getClass().getSimpleName() + ": " + e.getMessage();
        return req.createResponseBuilder(HttpStatus.INTERNAL_SERVER_ERROR)
                .header("Content-Type", "application/json")
                .body("{\"error\":\"" + escape(msg) + "\"}")
                .build();
    }

    private static String getenvOrThrow(String k) {
        String v = System.getenv(k);
        if (v == null || v.isBlank()) throw new IllegalStateException("Falta variable de entorno: " + k);
        return v;
    }

    private static String escape(String s) { return s == null ? "" : s.replace("\"", "\\\""); }
}
