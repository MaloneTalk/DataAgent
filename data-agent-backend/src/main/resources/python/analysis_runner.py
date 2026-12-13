import json
import math
import os
import runpy
import tempfile
from decimal import Decimal

WORKSPACE = os.getcwd()
tempfile.tempdir = WORKSPACE


def write_diagnostic(diagnostic):
    """仅传递诊断字段；异常消息、源码和打印内容可能包含完整数据，不能进入会话。"""
    with open(os.path.join(WORKSPACE, 'diagnostic.json'), 'w', encoding='utf-8') as target:
        json.dump(diagnostic, target)


def reject_result(code):
    """框架校验使用固定代码，由 Java 映射为不含输入值的修正说明。"""
    write_diagnostic({'type': 'ValueError', 'code': code})
    raise SystemExit(1)


def validate_result(result, options):
    if not isinstance(result, list) or any(not isinstance(row, dict) for row in result):
        reject_result('result_shape')
    if len(result) > options['max_rows']:
        reject_result('row_limit')
    columns = list(result[0]) if result else []
    keys = set(columns)
    for row in result:
        if set(row) != keys or any(not isinstance(key, str) for key in row):
            reject_result('columns')
        if any(value is not None and not isinstance(value, (str, int, float, bool, Decimal))
               for value in row.values()):
            reject_result('scalar')
        if any((isinstance(value, Decimal) and not value.is_finite()) or
               (isinstance(value, float) and not math.isfinite(value)) for value in row.values()):
            reject_result('finite')
    return columns


def write_result(result, max_bytes):
    encoder = json.JSONEncoder(ensure_ascii=False, allow_nan=False)
    with open('result.json', 'w', encoding='utf-8') as target:
        size = 2
        target.write('[')
        for index, row in enumerate(result):
            # 保留 Decimal 的原始数值精度，不经 float 中转。
            fields = (encoder.encode(key) + ':' +
                      (str(value) if isinstance(value, Decimal) else encoder.encode(value))
                      for key, value in row.items())
            chunk = (',' if index else '') + '{' + ','.join(fields) + '}'
            size += len(chunk.encode('utf-8'))
            if size > max_bytes:
                reject_result('result_bytes')
            target.write(chunk)
        target.write(']')


def write_excel(result, columns):
    from openpyxl import Workbook
    from openpyxl.cell import WriteOnlyCell
    workbook = Workbook(write_only=True)
    sheet = workbook.create_sheet('data')
    for row in [dict(zip(columns, columns)), *result]:
        cells = []
        for column in columns:
            value = row[column]
            if isinstance(value, int) and not isinstance(value, bool) and len(str(abs(value))) > 15:
                value = str(value)
            if isinstance(value, Decimal) and (len(value.as_tuple().digits) > 15 or
                    not Decimal(str(float(value))) == value):
                value = str(value)
            if isinstance(value, str) and len(value) > 32767:
                reject_result('excel_cell')
            cell = WriteOnlyCell(sheet, value=value)
            if isinstance(value, str):
                cell.data_type = 's'
            cells.append(cell)
        sheet.append(cells)
    workbook.save('result.xlsx')


def csv_cell(value):
    """CSV 与 Java 快照导出使用相同公式防护；只修改附件文本，不改变结果数据。"""
    if value is None:
        return ''
    text = str(value)
    stripped = text.lstrip()
    return "'" + text if stripped and stripped[0] in '=+-@' else text


def export_result(result, columns, options):
    output_format = options['output_format']
    if output_format == 'csv':
        import csv
        with open('result.csv', 'w', encoding='utf-8-sig', newline='') as target:
            writer = csv.writer(target)
            writer.writerow([csv_cell(column) for column in columns])
            writer.writerows([csv_cell(row[column]) for column in columns] for row in result)
    elif output_format == 'xlsx':
        write_excel(result, columns)
    if output_format and os.path.getsize('result.' + output_format) > options['max_bytes']:
        reject_result('export_bytes')


def exception_diagnostic(error):
    """只提取用户脚本中的位置；不序列化 traceback 文本、异常消息或局部变量。"""
    diagnostic = {'type': type(error).__name__[:80]}
    analysis_file = os.path.join(WORKSPACE, 'analysis.py')
    trace = error.__traceback__
    while trace is not None:
        if os.path.abspath(trace.tb_frame.f_code.co_filename) == analysis_file:
            diagnostic['line'] = trace.tb_lineno
        trace = trace.tb_next
    if isinstance(error, SyntaxError) and error.filename and os.path.abspath(error.filename) == analysis_file:
        diagnostic['line'] = error.lineno
        diagnostic['column'] = error.offset
    return diagnostic


def main():
    with open('input.json', encoding='utf-8') as source:
        snapshot = json.load(source, parse_float=Decimal)
    with open('options.json', encoding='utf-8') as source:
        options = json.load(source)
    values = runpy.run_path(os.path.join(WORKSPACE, 'analysis.py'), run_name='__main__', init_globals={
        'data': snapshot['rows'], 'columns': snapshot['columns']})
    result = values.get('result')
    result_columns = validate_result(result, options)
    write_result(result, options['max_bytes'])
    export_result(result, result_columns, options)


if __name__ == '__main__':
    try:
        main()
    except Exception as error:
        write_diagnostic(exception_diagnostic(error))
        raise SystemExit(1)
