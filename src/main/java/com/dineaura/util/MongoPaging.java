package com.dineaura.util;

import com.dineaura.dto.response.PageResult;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Phan trang cho cac API danh sach co bo loc tuy chon (dung MongoTemplate + Query). */
public final class MongoPaging {
    private MongoPaging() {
    }

    /** Dem tong theo bo loc, sau do lay dung trang can xem. {@code query} nen da co sort. */
    public static <T> PageResult<T> page(MongoTemplate template, Query query, Class<T> type,
                                         Integer page, Integer limit) {
        int p = PageResult.safePage(page);
        int l = PageResult.safeLimit(limit);
        long total = template.count(Query.of(query).limit(-1).skip(-1), type);
        List<T> items = template.find(Query.of(query).skip((long) (p - 1) * l).limit(l), type);
        return new PageResult<>(items, total, p, l);
    }

    /** Doi cac item sang view (mapper nhan ca trang de tra cuu gop 1 lan, tranh N+1). */
    public static <T, R> PageResult<R> map(PageResult<T> source, Function<List<T>, List<R>> mapper) {
        return new PageResult<>(mapper.apply(source.items()), source.total(), source.page(), source.limit());
    }

    /** Regex tim kiem khong phan biet hoa thuong, thoat ky tu dac biet de khong bi regex injection. */
    public static Pattern contains(String keyword) {
        return Pattern.compile(Pattern.quote(keyword.trim()), Pattern.CASE_INSENSITIVE);
    }

    /** Khoa ngoai luu dang ObjectId: dua ObjectId that vao Criteria cho chac, khong phu thuoc tu ep kieu. */
    public static ObjectId oid(String id) {
        return new ObjectId(Ids.require(id, "id"));
    }

    public static List<ObjectId> oids(Collection<String> ids) {
        return ids.stream().map(MongoPaging::oid).toList();
    }
}
