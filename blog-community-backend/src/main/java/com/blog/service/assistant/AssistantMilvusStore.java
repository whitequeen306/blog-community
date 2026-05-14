package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.blog.config.RagMilvusProperties;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.grpc.SearchResults;
import io.milvus.param.ConnectParam;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.RpcStatus;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.FlushParam;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.dml.DeleteParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.param.index.CreateIndexParam;
import io.milvus.response.SearchResultsWrapper;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Milvus：建 collection、写入向量、按 user 过滤检索、按文档删除。
 * 未启用或连接失败时方法安全降级（不写库 / 返回空检索）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssistantMilvusStore {

    public static final String FIELD_CHUNK_ID = "chunk_id";
    public static final String FIELD_USER_ID = "user_id";
    public static final String FIELD_DOCUMENT_ID = "document_id";
    public static final String FIELD_CHUNK_INDEX = "chunk_index";
    public static final String FIELD_EMBEDDING = "embedding";

    private final RagMilvusProperties milvusProperties;

    private final ReentrantLock initLock = new ReentrantLock();
    @Getter
    private volatile MilvusServiceClient client;
    private volatile boolean collectionReady;

    public boolean isEnabled() {
        return milvusProperties.isEnabled();
    }

    private MilvusServiceClient getOrCreateClient() {
        if (client != null) {
            return client;
        }
        initLock.lock();
        try {
            if (client != null) {
                return client;
            }
            ConnectParam.Builder b = ConnectParam.newBuilder()
                    .withConnectTimeout(10L, TimeUnit.SECONDS);
            if (StrUtil.isNotBlank(milvusProperties.getUri())) {
                b.withUri(milvusProperties.getUri());
            } else {
                b.withHost(milvusProperties.getHost()).withPort(milvusProperties.getPort());
            }
            if (StrUtil.isNotBlank(milvusProperties.getToken())) {
                b.withAuthorization(milvusProperties.getToken());
            }
            client = new MilvusServiceClient(b.build());
            return client;
        } finally {
            initLock.unlock();
        }
    }

    public void ensureCollection() {
        if (!isEnabled()) {
            return;
        }
        initLock.lock();
        try {
            MilvusServiceClient c = getOrCreateClient();
            String name = milvusProperties.getCollectionName();
            R<Boolean> has = c.hasCollection(HasCollectionParam.newBuilder().withCollectionName(name).build());
            if (has.getData() != null && Boolean.TRUE.equals(has.getData())) {
                loadIfNeeded(c, name);
                collectionReady = true;
                return;
            }
            int dim = Math.max(8, milvusProperties.getVectorDim());
            List<FieldType> fields = new ArrayList<>();
            fields.add(FieldType.newBuilder()
                    .withName(FIELD_CHUNK_ID)
                    .withDataType(DataType.Int64)
                    .withPrimaryKey(true)
                    .withAutoID(false)
                    .build());
            fields.add(FieldType.newBuilder()
                    .withName(FIELD_USER_ID)
                    .withDataType(DataType.Int64)
                    .build());
            fields.add(FieldType.newBuilder()
                    .withName(FIELD_DOCUMENT_ID)
                    .withDataType(DataType.Int64)
                    .build());
            fields.add(FieldType.newBuilder()
                    .withName(FIELD_CHUNK_INDEX)
                    .withDataType(DataType.Int32)
                    .build());
            fields.add(FieldType.newBuilder()
                    .withName(FIELD_EMBEDDING)
                    .withDataType(DataType.FloatVector)
                    .withDimension(dim)
                    .build());

            CreateCollectionParam create = CreateCollectionParam.newBuilder()
                    .withCollectionName(name)
                    .withDescription("Blog assistant RAG chunks")
                    .withFieldTypes(fields)
                    .build();
            R<RpcStatus> cr = c.createCollection(create);
            if (cr.getStatus() != R.Status.Success.getCode()) {
                log.warn("[assistant/milvus] createCollection failed: {}", cr.getMessage());
                return;
            }
            R<RpcStatus> idx = c.createIndex(CreateIndexParam.newBuilder()
                    .withCollectionName(name)
                    .withFieldName(FIELD_EMBEDDING)
                    .withIndexType(IndexType.IVF_FLAT)
                    .withMetricType(MetricType.COSINE)
                    .withExtraParam("{\"nlist\":128}")
                    .withSyncMode(Boolean.TRUE)
                    .build());
            if (idx.getStatus() != R.Status.Success.getCode()) {
                log.warn("[assistant/milvus] createIndex failed: {}", idx.getMessage());
            }
            loadIfNeeded(c, name);
            collectionReady = true;
            log.info("[assistant/milvus] collection ready name={} dim={}", name, dim);
        } catch (Exception ex) {
            log.warn("[assistant/milvus] ensureCollection error: {}", ex.getMessage());
        } finally {
            initLock.unlock();
        }
    }

    private static void loadIfNeeded(MilvusServiceClient c, String name) {
        R<RpcStatus> load = c.loadCollection(LoadCollectionParam.newBuilder().withCollectionName(name).build());
        if (load.getStatus() != R.Status.Success.getCode()) {
            log.debug("[assistant/milvus] loadCollection msg={}", load.getMessage());
        }
    }

    public void upsertChunk(long chunkId, long userId, long documentId, int chunkIndex, List<Float> embedding) {
        if (!isEnabled()) {
            return;
        }
        try {
            ensureCollection();
            if (!collectionReady) {
                return;
            }
            MilvusServiceClient c = getOrCreateClient();
            String name = milvusProperties.getCollectionName();
            List<InsertParam.Field> fld = new ArrayList<>();
            fld.add(new InsertParam.Field(FIELD_CHUNK_ID, Collections.singletonList(chunkId)));
            fld.add(new InsertParam.Field(FIELD_USER_ID, Collections.singletonList(userId)));
            fld.add(new InsertParam.Field(FIELD_DOCUMENT_ID, Collections.singletonList(documentId)));
            fld.add(new InsertParam.Field(FIELD_CHUNK_INDEX, Collections.singletonList(chunkIndex)));
            List<List<Float>> vec = Collections.singletonList(embedding);
            fld.add(new InsertParam.Field(FIELD_EMBEDDING, vec));

            InsertParam ins = InsertParam.newBuilder()
                    .withCollectionName(name)
                    .withFields(fld)
                    .build();
            R<?> ir = c.insert(ins);
            if (ir.getStatus() != R.Status.Success.getCode()) {
                log.warn("[assistant/milvus] insert failed chunkId={}: {}", chunkId, ir.getMessage());
                return;
            }
            c.flush(FlushParam.newBuilder().addCollectionName(name).build());
        } catch (Exception ex) {
            log.warn("[assistant/milvus] upsertChunk chunkId={}: {}", chunkId, ex.getMessage());
        }
    }

    public void deleteByDocument(long userId, long documentId) {
        if (!isEnabled()) {
            return;
        }
        try {
            if (!collectionReady) {
                ensureCollection();
            }
            if (!collectionReady) {
                return;
            }
            MilvusServiceClient c = getOrCreateClient();
            String name = milvusProperties.getCollectionName();
            String expr = FIELD_USER_ID + " == " + userId + " && " + FIELD_DOCUMENT_ID + " == " + documentId;
            DeleteParam del = DeleteParam.newBuilder()
                    .withCollectionName(name)
                    .withExpr(expr)
                    .build();
            R<?> dr = c.delete(del);
            if (dr.getStatus() != R.Status.Success.getCode()) {
                log.warn("[assistant/milvus] delete failed doc={}: {}", documentId, dr.getMessage());
            } else {
                c.flush(FlushParam.newBuilder().addCollectionName(name).build());
            }
        } catch (Exception ex) {
            log.warn("[assistant/milvus] deleteByDocument doc={}: {}", documentId, ex.getMessage());
        }
    }

    /**
     * @return chunk_id -> max Milvus score（COSINE，越大越相似）
     */
    public Map<Long, Float> search(long userId, List<Float> queryVector, int topK) {
        if (!isEnabled()) {
            return Collections.emptyMap();
        }
        try {
            if (!collectionReady) {
                ensureCollection();
            }
            if (!collectionReady) {
                return Collections.emptyMap();
            }
            MilvusServiceClient c = getOrCreateClient();
            String name = milvusProperties.getCollectionName();
            List<List<Float>> one = Collections.singletonList(queryVector);
            SearchParam sp = SearchParam.newBuilder()
                    .withCollectionName(name)
                    .withVectorFieldName(FIELD_EMBEDDING)
                    .withFloatVectors(one)
                    .withTopK(topK)
                    .withMetricType(MetricType.COSINE)
                    .withExpr(FIELD_USER_ID + " == " + userId)
                    .withOutFields(Collections.singletonList(FIELD_CHUNK_ID))
                    .build();
            R<SearchResults> sr = c.search(sp);
            if (sr.getStatus() != R.Status.Success.getCode() || sr.getData() == null || !sr.getData().hasResults()) {
                log.debug("[assistant/milvus] search empty: {}", sr.getMessage());
                return Collections.emptyMap();
            }
            SearchResultsWrapper w = new SearchResultsWrapper(sr.getData().getResults());
            Map<Long, Float> best = new LinkedHashMap<>();
            List<SearchResultsWrapper.IDScore> idScores = w.getIDScore(0);
            if (idScores == null || idScores.isEmpty()) {
                return Collections.emptyMap();
            }
            for (SearchResultsWrapper.IDScore idScore : idScores) {
                long chunkId = idScore.getLongID();
                float score = idScore.getScore();
                best.merge(chunkId, score, Math::max);
            }
            return best;
        } catch (Exception ex) {
            log.warn("[assistant/milvus] search: {}", ex.getMessage());
            return Collections.emptyMap();
        }
    }

    public String collectionName() {
        return milvusProperties.getCollectionName();
    }

    @PreDestroy
    public void shutdown() {
        MilvusServiceClient c = client;
        client = null;
        collectionReady = false;
        if (c != null) {
            try {
                c.close(3L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
