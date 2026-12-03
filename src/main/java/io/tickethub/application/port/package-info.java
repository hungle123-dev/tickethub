/**
 * Port của tầng application, chia theo chiều gọi (ADR-0002).
 *
 * <ul>
 *   <li>{@code driven}: interface mà use case cần từ bên ngoài, ví dụ {@code EventRepository}.
 *       Infrastructure cài đặt các interface này (dependency inversion).
 *   <li>{@code driving}: interface của chính use case để bên ngoài gọi vào. Ở M0 chưa có: các class
 *       use case như {@code CreateEvent} đóng luôn vai này. Sẽ tách ra ở M3.
 * </ul>
 */
package io.tickethub.application.port;
