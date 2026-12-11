package com.depottextile.store.service;

import com.depottextile.shared.ConflictException;
import com.depottextile.shared.NotFoundException;
import com.depottextile.store.RegisterInfo;
import com.depottextile.store.StoreDirectory;
import com.depottextile.store.StoreInfo;
import com.depottextile.store.dto.RegisterRequest;
import com.depottextile.store.dto.RegisterResponse;
import com.depottextile.store.dto.StoreRequest;
import com.depottextile.store.dto.StoreResponse;
import com.depottextile.store.entity.CashRegister;
import com.depottextile.store.entity.Store;
import com.depottextile.store.mapper.StoreMapper;
import com.depottextile.store.repository.CashRegisterRepository;
import com.depottextile.store.repository.StoreRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoreService implements StoreDirectory {

    private final StoreRepository stores;
    private final CashRegisterRepository registers;
    private final StoreMapper mapper;

    @Override
    public Optional<StoreInfo> findStore(UUID storeId) {
        return stores.findById(storeId).map(mapper::toInfo);
    }

    @Override
    public Optional<RegisterInfo> findRegister(UUID registerId) {
        return registers.findWithStoreById(registerId).map(mapper::toInfo);
    }

    public Page<StoreResponse> list(Pageable pageable) {
        return stores.findAll(pageable).map(mapper::toResponse);
    }

    public StoreResponse get(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public StoreResponse create(StoreRequest request) {
        rejectStoreCodeAlreadyUsed(request.code());
        Store store = new Store(request.code(), request.name());
        apply(request, store);
        return mapper.toResponse(stores.save(store));
    }

    @Transactional
    public StoreResponse update(UUID id, StoreRequest request) {
        Store store = find(id);
        if (!store.getCode().equals(request.code())) {
            rejectStoreCodeAlreadyUsed(request.code());
        }
        apply(request, store);
        return mapper.toResponse(store);
    }

    public Page<RegisterResponse> listRegisters(UUID storeId, Pageable pageable) {
        find(storeId);
        return registers.findByStoreId(storeId, pageable).map(mapper::toResponse);
    }

    @Transactional
    public RegisterResponse createRegister(UUID storeId, RegisterRequest request) {
        Store store = find(storeId);
        rejectRegisterCodeAlreadyUsed(storeId, request.code());
        CashRegister register = new CashRegister(store, request.code(), request.name());
        register.setActive(request.active());
        return mapper.toResponse(registers.save(register));
    }

    @Transactional
    public RegisterResponse updateRegister(UUID storeId, UUID registerId, RegisterRequest request) {
        CashRegister register = registers.findByIdAndStoreId(registerId, storeId)
                .orElseThrow(() -> new NotFoundException("store.register.not-found"));
        if (!register.getCode().equals(request.code())) {
            rejectRegisterCodeAlreadyUsed(storeId, request.code());
        }
        register.setCode(request.code());
        register.setName(request.name());
        register.setActive(request.active());
        return mapper.toResponse(register);
    }

    private static void apply(StoreRequest request, Store store) {
        store.setCode(request.code());
        store.setName(request.name());
        store.setAddress(request.address());
        store.setPhone(request.phone());
        store.setReceiptHeader(request.receiptHeader());
        store.setReceiptFooter(request.receiptFooter());
        store.setActive(request.active());
    }

    private Store find(UUID id) {
        return stores.findById(id).orElseThrow(() -> new NotFoundException("store.store.not-found"));
    }

    private void rejectStoreCodeAlreadyUsed(String code) {
        if (stores.existsByCode(code)) {
            throw new ConflictException("store.store.code-taken", code);
        }
    }

    private void rejectRegisterCodeAlreadyUsed(UUID storeId, String code) {
        if (registers.existsByStoreIdAndCode(storeId, code)) {
            throw new ConflictException("store.register.code-taken", code);
        }
    }
}
