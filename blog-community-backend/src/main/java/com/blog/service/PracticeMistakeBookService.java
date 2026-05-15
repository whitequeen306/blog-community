package com.blog.service;

import com.blog.dto.Result;
import com.blog.dto.vo.practice.PracticeGradeResultVO;
import com.blog.dto.vo.practice.PracticeMistakeVO;
import com.blog.dto.vo.practice.PracticeQuestionVO;

import java.util.List;

public interface PracticeMistakeBookService {

    /**
     * 根据判卷明细持久化错题。去重策略：同一 userId + paperId + questionNo 先删除旧行再插入新行（{@code tb_practice_mistake} 注释）。
     *
     * @return 写入的错题条数
     */
    int persistWrongAnswers(Long userId, Long paperId, PracticeGradeResultVO gradeResult, List<PracticeQuestionVO> questions);

    Result<Object> pageMyMistakes(Long page, Long size, Long paperIdFilter);

    Result<Object> deleteMyMistake(Long mistakeId);

    /** 批量删除当前用户名下的错题（忽略非本人或无效 id）。 */
    Result<Object> deleteMyMistakesBatch(List<Long> ids);

    /**
     * 单条错题完整详情（含从原卷回填的选择题选项），供前端弹窗展示。
     */
    Result<Object> getMyMistakeDetail(Long mistakeId);

    /**
     * 生成 Markdown 上传 MinIO；返回含 fileId 与下载路径占位（与现有的 /api/file/download/{fileId} 一致）。
     */
    Result<Object> exportMyMistakesMarkdown(Long paperIdFilter) throws Exception;

    /**
     * 仅导出当前用户名下、且 id 在列表中的错题（顺序与 ids 中首次出现顺序一致）；非法或他人 id 自动跳过。
     */
    Result<Object> exportMyMistakesMarkdownByIds(List<Long> ids) throws Exception;

    /** 按试卷聚合：仅返回当前用户仍有错题的试卷及条数、最近错题时间。 */
    Result<Object> listPapersWithMistakes();

    List<PracticeMistakeVO> listMineForExport(Long paperIdFilter);
}
